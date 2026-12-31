use std::collections::VecDeque;
use vte::{Params, Perform};

const HISTORY: usize = 2000;
const FG: u32 = 0xFFE0E0E0;
const PALETTE: [u32; 16] = [
    0xFF000000, 0xFFCD3131, 0xFF0DBC79, 0xFFE5E510, 0xFF2472C8, 0xFFBC3FBC, 0xFF11A8CD, 0xFFE5E5E5,
    0xFF666666, 0xFFF14C4C, 0xFF23D18B, 0xFFF5F543, 0xFF3B8EEA, 0xFFD670D6, 0xFF29B8DB, 0xFFFFFFFF,
];

#[derive(Clone, Copy)]
pub struct Cell {
    pub ch: char,
    pub fg: u32,
    pub bg: u32,
}

pub(crate) const BLANK: Cell = Cell { ch: ' ', fg: FG, bg: 0 };

pub struct Term {
    pub cols: usize,
    pub rows: usize,
    pub x: usize,
    pub y: usize,
    saved: (usize, usize),
    fg: u32,
    bg: u32,
    reverse: bool,
    pub(crate) top: usize,
    pub(crate) bottom: usize,
    pub(crate) main: Option<(VecDeque<Vec<Cell>>, usize, usize)>,
    pub reply: Vec<u8>,
    pub(crate) screen: VecDeque<Vec<Cell>>,
    history: VecDeque<Vec<Cell>>,
}

impl Term {
    pub fn new(cols: usize, rows: usize) -> Self {
        let screen = (0..rows).map(|_| vec![BLANK; cols]).collect();
        Term { cols, rows, x: 0, y: 0, saved: (0, 0), fg: FG, bg: 0, reverse: false, top: 0, bottom: rows - 1, main: None, reply: Vec::new(), screen, history: VecDeque::new() }
    }

    pub fn resize(&mut self, cols: usize, rows: usize) {
        while self.screen.len() > rows {
            if self.y > 0 {
                let line = self.screen.pop_front().unwrap_or_default();
                self.push_history(line);
                self.y -= 1;
            } else {
                self.screen.pop_back();
            }
        }
        self.screen.resize_with(rows, || vec![BLANK; cols]);
        self.screen.iter_mut().for_each(|l| l.resize(cols, BLANK));
        if let Some((main, x, y)) = self.main.as_mut() {
            main.resize_with(rows, || vec![BLANK; cols]);
            main.iter_mut().for_each(|l| l.resize(cols, BLANK));
            *x = (*x).min(cols - 1);
            *y = (*y).min(rows - 1);
        }
        self.top = 0;
        self.bottom = rows - 1;
        self.cols = cols;
        self.rows = rows;
        self.x = self.x.min(cols - 1);
        self.y = self.y.min(rows - 1);
    }

    pub fn history_len(&self) -> usize {
        self.history.len()
    }

    pub fn line(&self, row: usize, offset: usize) -> &[Cell] {
        let index = self.history.len() - offset + row;
        match self.history.get(index) {
            Some(line) => line,
            None => &self.screen[index - self.history.len()],
        }
    }

    pub(crate) fn push_history(&mut self, line: Vec<Cell>) {
        if self.history.len() == HISTORY {
            self.history.pop_front();
        }
        self.history.push_back(line);
    }

    fn newline(&mut self) {
        if self.y == self.bottom {
            self.scroll_up(self.top, 1);
        } else if self.y + 1 < self.rows {
            self.y += 1;
        }
    }

    pub(crate) fn erase(&mut self, row: usize, from: usize, to: usize) {
        let to = to.min(self.cols);
        self.screen[row][from.min(to)..to].fill(BLANK);
    }

    fn restore(&mut self) {
        self.x = self.saved.0.min(self.cols - 1);
        self.y = self.saved.1.min(self.rows - 1);
    }

    fn sgr(&mut self, params: &Params) {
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
                38 | 48 => {
                    let skip = match iter.next().map(|m| m[0]) {
                        Some(5) => 1,
                        Some(2) => 3,
                        _ => 0,
                    };
                    for _ in 0..skip {
                        iter.next();
                    }
                }
                _ => {}
            }
        }
    }
}

impl Perform for Term {
    fn print(&mut self, ch: char) {
        if self.x >= self.cols {
            self.x = 0;
            self.newline();
        }
        let (fg, bg) = if self.reverse {
            (if self.bg == 0 { 0xFF000000 } else { self.bg }, self.fg)
        } else {
            (self.fg, self.bg)
        };
        self.screen[self.y][self.x] = Cell { ch, fg, bg };
        self.x += 1;
    }

    fn execute(&mut self, byte: u8) {
        match byte {
            8 => self.x = self.x.min(self.cols - 1).saturating_sub(1),
            9 => self.x = ((self.x / 8 + 1) * 8).min(self.cols - 1),
            10..=12 => self.newline(),
            13 => self.x = 0,
            _ => {}
        }
    }

    fn esc_dispatch(&mut self, inter: &[u8], _ignore: bool, byte: u8) {
        match (inter.is_empty(), byte) {
            (true, b'7') => self.saved = (self.x, self.y),
            (true, b'8') => self.restore(),
            (true, b'M') if self.y == self.top => self.scroll_down(self.top, 1),
            (true, b'M') => self.y = self.y.saturating_sub(1),
            _ => {}
        }
    }

    fn csi_dispatch(&mut self, params: &Params, inter: &[u8], _ignore: bool, action: char) {
        if !inter.is_empty() {
            if inter == b"?" && (action == 'h' || action == 'l') {
                if params.iter().any(|p| matches!(p[0], 47 | 1047 | 1049)) {
                    self.alternate(action == 'h');
                }
            }
            return;
        }
        let mut iter = params.iter();
        let a = iter.next().map_or(0, |p| p[0] as usize);
        let b = iter.next().map_or(0, |p| p[0] as usize);
        let n = a.max(1);
        let (x, y, cols) = (self.x.min(self.cols - 1), self.y, self.cols);
        match action {
            'A' => self.y = y.saturating_sub(n),
            'B' => self.y = (y + n).min(self.rows - 1),
            'C' => self.x = (x + n).min(cols - 1),
            'D' => self.x = x.saturating_sub(n),
            'G' => self.x = (n - 1).min(cols - 1),
            'd' => self.y = (n - 1).min(self.rows - 1),
            'H' | 'f' => {
                self.y = (n - 1).min(self.rows - 1);
                self.x = (b.max(1) - 1).min(cols - 1);
            }
            'J' => match a {
                0 => {
                    self.erase(y, x, cols);
                    (y + 1..self.rows).for_each(|r| self.erase(r, 0, cols));
                }
                1 => {
                    (0..y).for_each(|r| self.erase(r, 0, cols));
                    self.erase(y, 0, x + 1);
                }
                _ => (0..self.rows).for_each(|r| self.erase(r, 0, cols)),
            },
            'K' => match a {
                0 => self.erase(y, x, cols),
                1 => self.erase(y, 0, x + 1),
                _ => self.erase(y, 0, cols),
            },
            'P' => {
                let n = n.min(cols - x);
                self.screen[y][x..].rotate_left(n);
                self.erase(y, cols - n, cols);
            }
            '@' => {
                let n = n.min(cols - x);
                self.screen[y][x..].rotate_right(n);
                self.erase(y, x, x + n);
            }
            'm' => self.sgr(params),
            'L' if y >= self.top && y <= self.bottom => self.scroll_down(y, n),
            'M' if y >= self.top && y <= self.bottom => self.scroll_up(y, n),
            'S' => self.scroll_up(self.top, n),
            'T' => self.scroll_down(self.top, n),
            'X' => self.erase(y, x, x + n),
            'r' => self.region(a, b),
            'n' => self.report(a),
            's' => self.saved = (x, y),
            'u' => self.restore(),
            _ => {}
        }
    }
}
