//! Draws Azzroid's icon, package/azzroid.png: `cargo run --profile fast --example icon`.
//! A phone with the mark of SigerOS on it, which is the one of `crates/brand` in the SigerOS repository.
use tiny_skia::{Color, FillRule, GradientStop, LinearGradient, Paint, Path, PathBuilder, Pixmap, Point, Shader, SpreadMode, Transform};

fn rgb(c: u32) -> Color { Color::from_rgba8((c >> 16) as u8, (c >> 8) as u8, c as u8, 255) }

fn down<'a>(from: (f32, f32), to: (f32, f32), top: u32, bottom: u32) -> Paint<'a> {
    let stops = vec![GradientStop::new(0.0, rgb(top)), GradientStop::new(1.0, rgb(bottom))];
    let shader = LinearGradient::new(Point::from_xy(from.0, from.1), Point::from_xy(to.0, to.1), stops, SpreadMode::Pad, Transform::identity());
    Paint { shader: shader.unwrap_or(Shader::SolidColor(rgb(top))), anti_alias: true, ..Default::default() }
}

fn rounded(x: f32, y: f32, w: f32, h: f32, r: f32) -> Path {
    let k = r * 0.4477; // how far the curve's handles stay from the corner
    let (x1, y1) = (x + w, y + h);
    let mut p = PathBuilder::new();
    p.move_to(x + r, y);
    p.line_to(x1 - r, y);
    p.cubic_to(x1 - k, y, x1, y + k, x1, y + r);
    p.line_to(x1, y1 - r);
    p.cubic_to(x1, y1 - k, x1 - k, y1, x1 - r, y1);
    p.line_to(x + r, y1);
    p.cubic_to(x + k, y1, x, y1 - k, x, y1 - r);
    p.line_to(x, y + r);
    p.cubic_to(x, y + k, x + k, y, x + r, y);
    p.close();
    p.finish().expect("a shape")
}

enum Pen { At(f32, f32), To(f32, f32), Curve((f32, f32), (f32, f32), (f32, f32)) }
use Pen::{At, Curve, To};

/// The mark is a siger, the golden crown of Lampung with nine points: the right half of its outline, from the top of the
/// middle point down to the middle of the lower edge. It is 2 wide and goes from y = -0.62 to 0.60.
const HALF: [Pen; 18] = [
    At(0.0, -0.62), Curve((0.02, -0.53), (0.125, -0.49), (0.125, -0.385)), Curve((0.125, -0.33), (0.10, -0.31), (0.10, -0.27)),
    Curve((0.155, -0.255), (0.205, -0.30), (0.215, -0.40)), Curve((0.275, -0.34), (0.315, -0.26), (0.28, -0.175)),
    Curve((0.255, -0.115), (0.18, -0.09), (0.18, -0.02)), Curve((0.18, 0.03), (0.21, 0.05), (0.245, 0.05)),
    Curve((0.315, 0.05), (0.345, -0.08), (0.345, -0.235)), Curve((0.41, -0.175), (0.445, -0.09), (0.44, 0.0)),
    Curve((0.437, 0.055), (0.465, 0.085), (0.51, 0.085)), Curve((0.59, 0.085), (0.625, -0.04), (0.62, -0.195)),
    Curve((0.69, -0.12), (0.72, 0.0), (0.70, 0.12)), Curve((0.69, 0.185), (0.715, 0.225), (0.76, 0.225)),
    Curve((0.845, 0.225), (0.875, 0.08), (0.85, -0.09)), Curve((0.955, 0.0), (1.008, 0.14), (0.985, 0.27)),
    Curve((0.96, 0.42), (0.87, 0.52), (0.73, 0.545)), Curve((0.50, 0.585), (0.25, 0.60), (0.0, 0.60)), To(0.0, 0.60),
];
/// What is engraved in it: the arch above the band.
const ARCH: [Pen; 4] = [At(0.0, 0.055), Curve((0.25, 0.055), (0.52, 0.165), (0.80, 0.40)), To(0.775, 0.425), Curve((0.50, 0.21), (0.25, 0.105), (0.0, 0.105))];

/// A half and its mirror image as one shape.
fn both(half: &[Pen]) -> Path {
    let mut p = PathBuilder::new();
    for side in [1.0, -1.0] {
        for step in half {
            match *step { At(x, y) => p.move_to(side * x, y), To(x, y) => p.line_to(side * x, y), Curve(a, b, c) => p.cubic_to(side * a.0, a.1, side * b.0, b.1, side * c.0, c.1) }
        }
        p.close();
    }
    p.finish().expect("a shape")
}

fn main() {
    let mut m = Pixmap::new(256, 256).expect("a picture");
    let whole = Transform::identity();
    let mut fill = |p: &Path, paint: &Paint| m.fill_path(p, paint, FillRule::Winding, whole, None);
    fill(&rounded(16.0, 16.0, 224.0, 224.0, 50.0), &down((0.0, 16.0), (0.0, 240.0), 0x35c9a5, 0x0b7a75));
    fill(&rounded(74.0, 36.0, 108.0, 184.0, 22.0), &down((0.0, 36.0), (0.0, 220.0), 0xffffff, 0xe6f1f2));
    fill(&rounded(83.0, 52.0, 90.0, 146.0, 9.0), &down((0.0, 52.0), (0.0, 198.0), 0x10263f, 0x081423));
    let grey = Paint { shader: Shader::SolidColor(rgb(0xb4c6cb)), anti_alias: true, ..Default::default() };
    fill(&rounded(112.0, 206.0, 32.0, 5.0, 2.5), &grey);
    let place = Transform::from_row(38.0, 0.0, 0.0, 38.0, 128.0, 126.0);
    m.fill_path(&both(&HALF), &down((0.0, -0.62), (0.0, 0.60), 0xffdc7c, 0xc98318), FillRule::Winding, place, None);
    m.fill_path(&both(&ARCH), &down((0.0, 0.0), (0.0, 1.0), 0x8a5208, 0x8a5208), FillRule::Winding, place, None);
    m.save_png("package/azzroid.png").expect("package/azzroid.png");
}
