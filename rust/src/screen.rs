use crate::term::{Term, BLANK};

impl Term {
    pub(crate) fn scroll_up(&mut self, from: usize, count: usize) {
        for _ in 0..count.min(self.bottom + 1 - from) {
            let Some(line) = self.screen.remove(from) else { return };
            if from == 0 && self.main.is_none() {
                self.push_history(line);
            }
            self.screen.insert(self.bottom, vec![BLANK; self.cols]);
        }
    }

    pub(crate) fn scroll_down(&mut self, from: usize, count: usize) {
        for _ in 0..count.min(self.bottom + 1 - from) {
            self.screen.remove(self.bottom);
            self.screen.insert(from, vec![BLANK; self.cols]);
        }
    }

    pub(crate) fn region(&mut self, top: usize, bottom: usize) {
        let top = top.max(1) - 1;
        let bottom = if bottom == 0 { self.rows } else { bottom.min(self.rows) } - 1;
        if top < bottom {
            (self.top, self.bottom, self.x, self.y) = (top, bottom, 0, 0);
        }
    }

    pub(crate) fn alternate(&mut self, enable: bool) {
        if enable && self.main.is_none() {
            self.main = Some((self.screen.clone(), self.x, self.y));
            (0..self.rows).for_each(|r| self.erase(r, 0, self.cols));
            (self.x, self.y) = (0, 0);
        } else if !enable {
            if let Some((screen, x, y)) = self.main.take() {
                (self.screen, self.x, self.y) = (screen, x, y);
            }
        }
        (self.top, self.bottom) = (0, self.rows - 1);
    }

    pub(crate) fn report(&mut self, kind: usize) {
        match kind {
            5 => self.reply.extend_from_slice(b"\x1b[0n"),
            6 => {
                let column = self.x.min(self.cols - 1) + 1;
                self.reply.extend_from_slice(format!("\x1b[{};{}R", self.y + 1, column).as_bytes());
            }
            _ => {}
        }
    }
}
