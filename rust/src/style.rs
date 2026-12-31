use crate::term::{Term, FG, PALETTE};
use vte::Params;

fn indexed(n: u32) -> u32 {
    let level = |v: u32| if v == 0 { 0 } else { 55 + v * 40 };
    match n {
        0..=15 => PALETTE[n as usize],
        16..=231 => {
            let c = n - 16;
            0xFF000000 | level(c / 36) << 16 | level(c / 6 % 6) << 8 | level(c % 6)
        }
        _ => 0xFF000000 | (8 + (n - 232) * 10) * 0x010101,
    }
}

impl Term {
    pub(crate) fn sgr(&mut self, params: &Params) {
        let mut iter = params.iter();
        while let Some(p) = iter.next() {
            match p[0] {
                0 => (self.fg, self.bg, self.reverse) = (FG, 0, false),
                7 => self.reverse = true,
                27 => self.reverse = false,
                39 => self.fg = FG,
                49 => self.bg = 0,
                n @ 30..=37 => self.fg = PALETTE[(n - 30) as usize],
                n @ 90..=97 => self.fg = PALETTE[(n - 82) as usize],
                n @ 40..=47 => self.bg = PALETTE[(n - 40) as usize],
                n @ 100..=107 => self.bg = PALETTE[(n - 92) as usize],
                n @ (38 | 48) => {
                    let mut next = || iter.next().map_or(0, |m| m[0].min(255) as u32);
                    let color = match next() {
                        5 => indexed(next()),
                        2 => 0xFF000000 | next() << 16 | next() << 8 | next(),
                        _ => continue,
                    };
                    if n == 38 {
                        self.fg = color;
                    } else {
                        self.bg = color;
                    }
                }
                _ => {}
            }
        }
    }
}
