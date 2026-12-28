//! Skip only cells whose terrain density is provably non-positive.
//! Each lattice corner gets a one-sided bound on the same density expression.
use super::*;
use modern::{Binary as B, Node as M, Unary as U};

#[derive(Clone, Copy)]
enum Bound {
    Blended { base: Id, noise: Id },
    // The selected branch is a minimum. Its first operand already
    // bounds the entire branch, even if it adds independent terrain.
    Selected { selector: Id, limit: Id },
    // No finite bound on the other operand. Inspect the actual corner.
    Corner(Id),
}

#[derive(Clone, Copy)]
pub(crate) struct Sky {
    bound: Bound,
    all_corners: bool,
    lo: f64,
    hi: f64,
    from: i32,
    w: i32,
    h: i32,
}
impl Graph {
    fn modern_node(&self, id: Id) -> Option<&M> {
        if let Node::Modern(n) = &self.nodes[id] {
            Some(n)
        } else {
            None
        }
    }
    fn finite_sky(&self, id: Id) -> bool {
        let (a, b) = self.global_range(id);
        a.is_finite() && b.is_finite() && a.abs().max(b.abs()) < f32::MAX as f64 / 16.
    }
    // Match the positive scale, two vertical slides and range-selected
    // minimum. Neither the seed nor the dimension name selects this plan.
    fn modern_sky(&self, root: Id) -> Option<Sky> {
        let mut id = root;
        if let M::Binary(B::Add, a, b) = *self.modern_node(id)? {
            if !matches!(self.modern_node(b)?, M::Beard) {
                return None;
            }
            id = a;
        }
        let M::Binary(B::Min, a, _) = *self.modern_node(id)? else {
            return None;
        };
        let M::Unary(U::Squeeze, interp) = *self.modern_node(a)? else {
            return None;
        };
        let M::Interpolated {
            input, xz: w, y: h, ..
        } = *self.modern_node(interp)?
        else {
            return None;
        };
        if !self.finite_sky(input) || w != 4 || h != 8 {
            return None;
        }
        let M::Binary(B::Mul, v, k) = *self.modern_node(input)? else {
            return None;
        };
        let M::Constant(c) = *self.modern_node(k)? else {
            return None;
        };
        if !(0.5..=1.).contains(&c) {
            return None;
        }
        let M::Lerp(low, _, upper) = *self.modern_node(v)? else {
            return None;
        };
        let M::Gradient {
            axis: 1,
            from: l,
            to: from,
            value: 0.,
            factor,
            tiling: 0,
        } = *self.modern_node(low)?
        else {
            return None;
        };
        if from <= l || from.checked_sub(l)? as f32 * factor != 1. {
            return None;
        }
        let M::Lerp(high, cap, branch) = *self.modern_node(upper)? else {
            return None;
        };
        let M::Constant(limit) = *self.modern_node(cap)? else {
            return None;
        };
        let M::Gradient {
            axis: 1,
            from: start,
            to: end,
            value: 1.,
            factor,
            tiling: 0,
        } = *self.modern_node(high)?
        else {
            return None;
        };
        if !(-1. ..=-0.01).contains(&limit)
            || end <= start
            || end.checked_sub(start)? as f32 * factor != -1.
        {
            return None;
        }
        let M::Range(slope, lo, hi, yes, _) = *self.modern_node(branch)? else {
            return None;
        };
        let M::Binary(B::Min, s, _) = *self.modern_node(yes)? else {
            return None;
        };
        let M::Binary(B::Add, base, noise) = *self.modern_node(slope)? else {
            return None;
        };
        if s != slope || !matches!(self.modern_node(noise)?,M::Blended(b) if b.supports_sky_bound())
        {
            return None;
        }
        Some(Sky {
            bound: Bound::Blended { base, noise },
            all_corners: false,
            lo: lo as f64,
            hi: hi as f64,
            from,
            w,
            h,
        })
    }
    fn classic_sky(&self, root: Id, w: i32, h: i32, preview: bool) -> Option<Sky> {
        let n = &self.nodes;
        let Node::Binary(Binary::Min, a, _) = n[root] else {
            return None;
        };
        let Node::Unary(Unary::Squeeze, mul) = n[a] else {
            return None;
        };
        // Some routers place the positive scale inside the interpolation.
        // Recognize that shape only for the raw preview estimator. Never
        // reinterpret its interpolation corners for the exact sky proof.
        let (k, input) = match n[mul] {
            Node::Binary(Binary::Mul, k, interp) => {
                let Node::Marker(Marker::Interpolated(_), input) = n[interp] else { return None; };
                (k, input)
            }
            Node::Marker(Marker::Interpolated(_), scaled) if preview => {
                let Node::Binary(Binary::Mul, k, input) = n[scaled] else { return None; };
                (k, input)
            }
            _ => return None,
        };
        let Node::Constant(scale) = n[k] else {
            return None;
        };
        if !(0.5..=1.).contains(&scale) {
            return None;
        }
        let finite = self.finite_sky(input);
        let slide = |id: Id, up: bool| {
            let Node::Binary(Binary::Add, offset, m) = n[id] else {
                return None;
            };
            let Node::Constant(v) = n[offset] else {
                return None;
            };
            let Node::Binary(Binary::Mul, g, sum) = n[m] else {
                return None;
            };
            let Node::Gradient(l, r, a, b) = n[g] else {
                return None;
            };
            let Node::Binary(Binary::Add, neg, child) = n[sum] else {
                return None;
            };
            let Node::Constant(other) = n[neg] else {
                return None;
            };
            if l >= r
                || v != -other
                || v.abs() > 1.
                || if up {
                    a != 0. || b != 1.
                } else {
                    a != 1. || b != 0. || v > -0.01
                }
            {
                return None;
            }
            Some((child, r))
        };
        let (upper, from) = slide(input, true)?;
        let (branch, _) = slide(upper, false)?;
        let Node::Range(slope, lo, hi, yes, _) = n[branch] else {
            return None;
        };
        let Node::Binary(Binary::Min, limit, caves) = n[yes] else {
            return None;
        };
        let bound = match n[slope] {
            Node::Binary(Binary::Add, base, noise)
                if finite && !self.stateful_columns && limit == slope && matches!(n[noise], Node::Blended(_)) =>
                    Bound::Blended { base, noise },
            _ if self.global_range(caves).0 >= -1.0e6 && self.finite_sky(caves) => Bound::Selected { selector: slope, limit },
            _ => Bound::Corner(input),
        };
        Some(Sky {
            bound,
            all_corners: !finite,
            lo,
            hi,
            from,
            w,
            h,
        })
    }
    pub(crate) fn classic_preview_shape(&self, w: i32, h: i32) -> bool {
        !self.modern && w == 4 && matches!(h, 4 | 8) && !self.exposed_column_order
            && self.root("final_density").ok().and_then(|id| self.classic_sky(id, w, h, true)).is_some()
    }
    pub(crate) fn compile_sky(&self, w: i32, h: i32) -> Option<Sky> {
        if w != 4 || !matches!(h, 4 | 8) || self.exposed_column_order {
            return None;
        }
        let root = self.root("final_density").ok()?;
        // The modern volume evaluator has its own stricter geometry.
        // Classic graphs with unbounded inputs must inspect zero-weight
        // corners too, since 0 * infinity can invalidate interpolation.
        if self.modern {
            if self.stateful_columns || h != 8 { return None; }
            self.modern_sky(root)
        } else {
            self.classic_sky(root, w, h, false)
        }
    }
}

impl Sky {
    // For the selected range, min(slope, caves) <= slope. Above the
    // lower slide, the upper slide only mixes this with a negative cap.
    // Positive scaling, interpolation and squeeze preserve the sign. Stop
    // as soon as either the range or the negative sign becomes uncertain.
    fn air_layer(
        self,
        g: &Graph,
        s: &mut Scratch,
        [x, y, z]: [i32; 3],
        shared: bool,
        volume: Option<ModernVolume>,
    ) -> bool {
        let w = self.w;
        let x0 = x.div_euclid(w) * w;
        let z0 = z.div_euclid(w) * w;
        // A column on a lattice edge can ignore zero weights. A cached
        // ceiling belongs to every X/Z in the cell and needs all four.
        for dx in 0..=i32::from(shared || x != x0) {
            for dz in 0..=i32::from(shared || z != z0) {
                let p = [x0 + w * dx, y, z0 + w * dz];
                let (base_id, noise) = match self.bound {
                    Bound::Blended { base, noise } => (base, noise),
                    Bound::Selected { selector, limit } => {
                        let value = g.compute(selector, p, Mode::Single, s);
                        if !(self.lo <= value && value < self.hi) { return false; }
                        let upper = if limit == selector { value } else {
                            g.compute(limit, p, Mode::Single, s)
                        };
                        // Lower slide is complete, the upper slide mixes
                        // with a cap <= -0.01. Keep an interpolation margin.
                        if !(-10000.0..-0.002).contains(&upper) { return false; }
                        continue;
                    }
                    Bound::Corner(id) => {
                        let value = if let Some(&v) = s.corners.get(&(id, p)) {
                            v
                        } else {
                            let v = g.compute(id, p, Mode::Single, s);
                            if s.corners.len() < 262144 { s.corners.insert((id, p), v); }
                            v
                        };
                        if !(-10000.0..-0.002).contains(&value) { return false; }
                        continue;
                    }
                };
                let base = if let Some(v) = volume {
                    g.compute_in_volume(base_id, p, Mode::Slice, v, s)
                } else {
                    g.compute(base_id, p, Mode::Single, s)
                };
                // Both kernels have magnitude below three. Leave room for
                // FP32 addition at the range boundary as well as at zero.
                const PAD: f64 = 0.002;
                if !(base.abs() < 10000. && base - 3. >= self.lo) {
                    return false;
                }
                let target = self.hi.min(0.) - base - PAD;
                let upper = match &g.nodes[noise] {
                    Node::Blended(n) => n.raw_upper(p, target),
                    Node::Modern(n) => {
                        if let M::Blended(b) = &**n {
                            b.sky_bound(p, target)
                        } else {
                            return false;
                        }
                    }
                    _ => return false,
                };
                if !(upper < target) {
                    return false;
                }
            }
        }
        true
    }
    /// Exclusive starting height for the ordinary descending search. The
    /// first uncertain layer is the bottom of the first cell still needed.
    pub(crate) fn ceiling(
        self,
        g: &Graph,
        s: &mut Scratch,
        [x, z]: [i32; 2],
        bottom: i32,
        top: i32,
        shared: bool,
    ) -> i32 {
        let h = self.h;
        // A vertical cache hidden under Flat is pure only inside its
        // owning lattice. The initial-density router may still be ordered.
        if !g.modern && (s.span != 16 || s.origin_x != (x & !15)
            || s.origin_z != (z & !15) || s.width != self.w || s.height != h
            || s.beard != 0. || g.exposed_column_order)
        {
            return top;
        }
        let shared = shared || self.all_corners;
        let volume = if g.modern {
            let Some(v) = s.modern_volume else { return top };
            if v.size != [16, top - bottom, 16]
                || v.origin != [x & !15, bottom, z & !15]
                || v.step != [1; 3]
            {
                return top;
            }
            Some(
                modern::interpolation_context(
                    Some(v),
                    [x & !3, bottom, z & !3],
                    [self.w, h, self.w],
                    Mode::Cell,
                )
                .1,
            )
        } else {
            None
        };
        // A 16-block chunk has 5x5 lattice columns. Each entry proves every
        // layer from the world top through that Y for ONE corner only. A
        // neighbouring cell may extend this proof but must check its other
        // nonzero-weight corners independently. Raw previews never use it.
        let x0 = x.div_euclid(self.w) * self.w;
        let z0 = z.div_euclid(self.w) * self.w;
        let mut start = bottom;
        for dx in 0..=i32::from(shared || x != x0) {
            for dz in 0..=i32::from(shared || z != z0) {
                let (xx, zz) = (x0 + dx * self.w, z0 + dz * self.w);
                let (a, b) = (xx - s.origin_x, zz - s.origin_z);
                let local = (0..=16).contains(&a) && (0..=16).contains(&b);
                let slot = if local { ((a >> 2) * 5 + (b >> 2)) as usize } else { 0 };
                // A failed proof ends this corner's scan. Revisiting the
                // corner cannot extend it. Keep partial scans local: they
                // may only have stopped at a neighbour's higher ceiling.
                let bit = 1u32 << slot;
                if local && s.sky_finished & bit != 0 {
                    start = start.max(s.sky_corners[slot]);
                    if start >= top { return top; }
                    continue;
                }
                let key = if local && s.span == 16 && (s.origin_x | s.origin_z) & 15 == 0 {
                    sky_cache::SkyCache::key(xx, zz, a == 16, b == 16)
                } else { None };
                if local && s.sky_corners[slot] == i32::MAX {
                    if let Some(proof) = key.and_then(|k| g.sky_cache.get(k)) {
                        s.sky_corners[slot] = proof;
                        s.sky_finished |= bit;
                        start = start.max(proof);
                        if start >= top { return top; }
                        continue;
                    }
                }
                let mut y = if local && s.sky_corners[slot] != i32::MAX {
                    s.sky_corners[slot] - h
                } else { top };
                while y >= self.from && y >= start {
                    if !self.air_layer(g, s, [xx, y, zz], false, volume) {
                        if local {
                            let proof = (y + h).min(top);
                            s.sky_corners[slot] = proof;
                            s.sky_finished |= bit;
                            if let Some(k) = key { g.sky_cache.put(k, proof); }
                        }
                        break;
                    }
                    y -= h;
                }
                if local && y < top {
                    s.sky_corners[slot] = y + h;
                }
                start = start.max(y + h);
                if start >= top { return top; }
            }
        }
        start
    }
    // A non-aligned Raw sample uses a local 2x2x2 volume, not the display
    // chunk. Preserve the caller's original sampling phase and bisection.
    pub(crate) fn preview_air(self, g: &Graph, s: &mut Scratch, [x, y, z]: [i32; 3]) -> bool {
        if !g.modern || s.beard != 0. || y.rem_euclid(self.h) == 0 {
            return false;
        }
        let bottom = y.div_euclid(self.h) * self.h;
        if bottom < self.from {
            return false;
        }
        let grid = [self.w, self.h, self.w];
        let origin = [x & !3, bottom, z & !3];
        let volume = Some(modern::interpolation_context(None, origin, grid, Mode::Raw).1);
        self.air_layer(g, s, [x, bottom + self.h, z], false, volume)
            && self.air_layer(g, s, [x, bottom, z], false, volume)
    }
}
