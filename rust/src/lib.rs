mod pty;
mod screen;
mod style;
mod term;

use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jint, jintArray, jlong, jstring};
use jni::JNIEnv;
use std::fs::File;
use std::io::{Read, Write};
use std::process::Child;
use std::ptr::null_mut;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::thread;
use term::Term;

struct Shared {
    term: Mutex<Term>,
    dirty: AtomicBool,
    closed: AtomicBool,
}

struct Session {
    master: File,
    child: Child,
    shared: Arc<Shared>,
}

fn create(shell: &str, home: &str, cols: u16, rows: u16) -> std::io::Result<Session> {
    let (master, child) = pty::spawn(shell, home, cols, rows)?;
    let mut reader = master.try_clone()?;
    let shared = Arc::new(Shared {
        term: Mutex::new(Term::new(cols as usize, rows as usize)),
        dirty: AtomicBool::new(true),
        closed: AtomicBool::new(false),
    });
    let output = shared.clone();
    let mut writer = master.try_clone()?;
    thread::spawn(move || {
        let mut parser = vte::Parser::new();
        let mut buffer = [0u8; 8192];
        while let Ok(n @ 1..) = reader.read(&mut buffer) {
            let Ok(mut term) = output.term.lock() else { break };
            for &byte in &buffer[..n] {
                parser.advance(&mut *term, byte);
            }
            output.dirty.store(true, Ordering::Release);
            let reply = std::mem::take(&mut term.reply);
            drop(term);
            if !reply.is_empty() && writer.write_all(&reply).is_err() {
                break;
            }
        }
        output.closed.store(true, Ordering::Release);
    });
    Ok(Session { master, child, shared })
}

unsafe fn session<'a>(handle: jlong) -> Option<&'a mut Session> {
    (handle as *mut Session).as_mut()
}

fn size(value: jint) -> u16 {
    value.clamp(2, 500) as u16
}

#[no_mangle]
pub extern "system" fn Java_com_terust_app_Native_start(
    mut env: JNIEnv, _: JClass, shell: JString, home: JString, cols: jint, rows: jint,
) -> jlong {
    let Ok(shell) = env.get_string(&shell).map(String::from) else { return 0 };
    let Ok(home) = env.get_string(&home).map(String::from) else { return 0 };
    create(&shell, &home, size(cols), size(rows))
        .map_or(0, |s| Box::into_raw(Box::new(s)) as jlong)
}

#[no_mangle]
pub extern "system" fn Java_com_terust_app_Native_write(
    env: JNIEnv, _: JClass, handle: jlong, data: JByteArray,
) {
    if let (Some(s), Ok(bytes)) = (unsafe { session(handle) }, env.convert_byte_array(&data)) {
        let _ = s.master.write_all(&bytes);
    }
}

#[no_mangle]
pub extern "system" fn Java_com_terust_app_Native_resize(
    _: JNIEnv, _: JClass, handle: jlong, cols: jint, rows: jint,
) {
    let Some(s) = (unsafe { session(handle) }) else { return };
    let (cols, rows) = (size(cols), size(rows));
    if let Ok(mut term) = s.shared.term.lock() {
        term.resize(cols as usize, rows as usize);
        s.shared.dirty.store(true, Ordering::Release);
    }
    let _ = pty::resize(&s.master, cols, rows);
}

#[no_mangle]
pub extern "system" fn Java_com_terust_app_Native_snapshot(
    env: JNIEnv, _: JClass, handle: jlong, offset: jint, force: jni::sys::jboolean,
) -> jintArray {
    let Some(s) = (unsafe { session(handle) }) else { return null_mut() };
    if !s.shared.dirty.swap(false, Ordering::AcqRel) && force == 0 {
        return null_mut();
    }
    let Ok(term) = s.shared.term.lock() else { return null_mut() };
    let offset = (offset.max(0) as usize).min(term.history_len());
    let cursor_y = term.y + offset;
    let mut data = vec![
        term.cols as jint,
        term.rows as jint,
        term.x.min(term.cols - 1) as jint,
        cursor_y as jint,
        term.history_len() as jint,
    ];
    for row in 0..term.rows {
        let line = term.line(row, offset);
        for col in 0..term.cols {
            let cell = line.get(col);
            data.push(cell.map_or(32, |c| c.ch as jint));
            data.push(cell.map_or(0, |c| c.fg as jint));
            data.push(cell.map_or(0, |c| c.bg as jint));
        }
    }
    let Ok(array) = env.new_int_array(data.len() as jint) else { return null_mut() };
    if env.set_int_array_region(&array, 0, &data).is_err() {
        return null_mut();
    }
    array.into_raw()
}

fn java_string(env: &mut JNIEnv, value: Option<String>) -> jstring {
    value.and_then(|v| env.new_string(v).ok()).map_or(null_mut(), |v| v.into_raw())
}

#[no_mangle]
pub extern "system" fn Java_com_terust_app_Native_text(mut env: JNIEnv, _: JClass, handle: jlong) -> jstring {
    let text = unsafe { session(handle) }.and_then(|s| s.shared.term.lock().ok().map(|t| t.text()));
    java_string(&mut env, text)
}

#[no_mangle]
pub extern "system" fn Java_com_terust_app_Native_event(mut env: JNIEnv, _: JClass, handle: jlong) -> jstring {
    let event = unsafe { session(handle) }
        .and_then(|s| s.shared.term.lock().ok().and_then(|mut t| t.events.pop_front()));
    java_string(&mut env, event)
}

#[no_mangle]
pub extern "system" fn Java_com_terust_app_Native_isClosed(
    _: JNIEnv, _: JClass, handle: jlong,
) -> jni::sys::jboolean {
    unsafe { session(handle) }.map_or(1, |s| s.shared.closed.load(Ordering::Acquire) as u8)
}

#[no_mangle]
pub extern "system" fn Java_com_terust_app_Native_stop(_: JNIEnv, _: JClass, handle: jlong) {
    if handle != 0 {
        let mut s = unsafe { Box::from_raw(handle as *mut Session) };
        unsafe { libc::kill(-(s.child.id() as libc::pid_t), libc::SIGKILL) };
        let _ = s.child.wait();
    }
}
