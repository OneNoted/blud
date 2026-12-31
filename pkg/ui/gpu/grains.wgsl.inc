fn orbit(angle: f32) -> vec2f {
    return vec2f(cos(angle), sin(angle));
}

fn grain(shape: f32, i: f32, t: f32) -> vec4f {
    let tau: f32 = 6.28318531;
    if (shape == 0.0) {
        let k: f32 = i / 16.0;
        let v: f32 = fract(t * 0.72 - k);
        let lit: f32 = (1.0 - smoothstep(0.0, 0.96, v)) + smoothstep(0.88, 1.0, v);
        return vec4f(orbit(tau * (k - 0.25)) * 5.8, 1.15 + 1.65 * lit, 0.08 + 0.82 * lit);
    }
    if (shape == 1.0) {
        let distance: f32 = sqrt((i + 0.5) / 16.0);
        return vec4f(orbit(2.39996 * i) * (5.95 * distance), 2.85 - 0.7 * distance, 0.88 - 0.6 * distance);
    }
    if (shape == 2.0) {
        let scan: f32 = fract(t / 3.0) * 19.0;
        let d: f32 = scan - 1.0 - i;
        let lit: f32 = exp(-0.49 * max(d, -d * 3.0)) * smoothstep(0.0, 0.75, scan) * (1.0 - smoothstep(17.0, 19.0, scan));
        let row: f32 = floor(i / 4.0);
        let size: f32 = select(1.65 + 1.5 * lit, 0.0, i >= 14.0);
        return vec4f((i - row * 4.0 - 1.5) * 3.4, (row - 1.5) * 3.7, size, 0.25 + 0.75 * lit);
    }
    if (shape == 3.0) {
        let angle: f32 = tau * fract(t * 0.3);
        let center: vec2f = vec2f(-1.5) + orbit(angle) * 1.2;
        if (i < 11.0) {
            let k: f32 = i / 11.0;
            let l: f32 = 0.5 + 0.5 * cos(tau * (fract(t * 0.55) - k));
            return vec4f(center + orbit(tau * (k - 0.25)) * 4.1, 1.8 + 0.7 * l * l, 0.28 + 0.61 * l * l);
        }
        if (i < 15.0) { return vec4f(center + vec2f(3.35 + (i - 11.0) * 0.92), 2.15, 0.42); }
        return vec4f(center - vec2f(0.9, 0.7), 2.3 * smoothstep(0.0, 1.0, sin(2.0 * angle)), 1.0);
    }
    if (shape == 4.0) {
        let row: f32 = floor(i / 5.0);
        let col: f32 = i - row * 5.0;
        let sweep: f32 = fract(t * 0.6) * 11.0;
        let d: f32 = sweep - 1.5 - (col + row * 1.4);
        let fade: f32 = smoothstep(0.0, 0.9, sweep) * (1.0 - smoothstep(9.4, 11.0, sweep));
        let b: f32 = exp(-d * d * 1.1) * fade;
        let trail: f32 = smoothstep(0.0, 1.0, d) * exp(-max(d, 0.0) * 0.6) * fade;
        if (i == 15.0) { return vec4f(0.0); }
        return vec4f((col - 2.0) * 2.9, (row - 1.0) * 4.25 - 1.9 * b, 1.65 + 1.3 * b, 0.23 + 0.74 * b + 0.44 * trail);
    }
    if (shape == 5.0) {
        let way: vec2f = vec2f(0.765, -0.644);
        let head: f32 = 3.9 + 0.35 * sin(tau * fract(t * 0.4));
        if (i == 0.0) { return vec4f(way * head, 6.0, 0.46); }
        if (i == 1.0) { return vec4f(way * (head + 0.96), 3.0, 0.98); }
        let row: f32 = floor((i - 2.0) / 3.0);
        let lane: f32 = i - 3.0 - row * 3.0;
        let v: f32 = fract(t * select(1.0, 0.9, lane == 0.0) - row * 0.2 + lane * 0.31);
        let size: f32 = 2.9 * (1.0 - 0.62 * v) * smoothstep(0.0, 0.08, v) * (1.0 - smoothstep(0.8, 1.0, v));
        let side: vec2f = vec2f(way.y, -way.x) * (lane * 2.1 * (1.0 - 0.8 * v));
        return vec4f(way * (3.5 - 12.5 * v) + side, size, 0.04 + 0.9 * pow(1.0 - v, 1.4));
    }
    if (shape == 6.0) {
        let side: f32 = select(-1.0, 1.0, fract(i * 0.5) > 0.0);
        if (i < 2.0) { return vec4f(side * 2.15, -6.25, 2.65, 0.49); }
        if (i < 4.0) { return vec4f(side * 1.8, -3.6, 2.1, 0.33); }
        if (i < 6.0) { return vec4f(side * 3.25, -0.55, 2.25, 0.33); }
        if (i < 8.0) { return vec4f(side * 5.0, 2.55, 2.3, 0.33); }
        if (i < 12.0) { return vec4f((i - 9.5) * 3.45, 5.65, 2.55, 0.42); }
        let v: f32 = fract(t * 0.45 + i * 0.25);
        let x: f32 = sin(i * 2.4 + tau * fract(t * 0.25)) * max(0.4, 2.8 - 3.6 * v);
        return vec4f(x, 4.85 - 9.0 * v, (1.55 + 0.55 * v) * smoothstep(0.0, 0.12, v) * (1.0 - smoothstep(0.82, 1.0, v)), 0.56 + 0.44 * v);
    }
    if (shape == 7.0) {
        let base: vec2f = vec2f(-5.2, 5.2);
        if (i == 0.0) { return vec4f(base, 3.2, 0.76); }
        let row: f32 = select(select(2.0, 1.0, i < 9.0), 0.0, i < 4.0);
        let k: f32 = i - (row + 1.0) * (row + 1.0);
        let angle: f32 = (k + 0.5) / (3.0 + row * 2.0) * tau * 0.25;
        let wave: f32 = fract(t * 0.65 - row * 0.24);
        let lit: f32 = 1.0 - smoothstep(0.0, 0.68, wave) + smoothstep(0.84, 1.0, wave);
        return vec4f(base + orbit(angle - tau * 0.25) * (4.2 + row * 3.7), 1.55 + 1.15 * lit, 0.21 + 0.77 * lit);
    }
    if (shape == 8.0) {
        if (i == 0.0) { return vec4f(0.0, 0.0, 4.4, 0.5); }
        let j: f32 = floor((i - 1.0) / 3.0);
        let k: f32 = i - 1.0 - j * 3.0;
        let radius: f32 = select(select(6.65, 5.6, k == 1.0), 4.1, k == 0.0);
        let speed: f32 = select(select(0.15, -0.2, k == 1.0), 0.3, k == 0.0);
        let angle: f32 = tau * fract(t * speed) + k * 2.1 - sign(speed) * j * 0.34;
        let l: f32 = 1.0 - j * 0.2;
        return vec4f(orbit(angle) * vec2f(1.0, 0.92) * radius, 2.8 * l, 0.08 + 0.86 * l * l);
    }
    if (shape == 9.0) {
        let v: f32 = fract(t * 0.375) * 23.0;
        let row: f32 = floor(i / 6.0);
        let d: f32 = v - i;
        let lit: f32 = exp(-max(d - 0.3, 0.0) * 0.75);
        let show: f32 = smoothstep(0.0, 0.6, d) * (1.0 - smoothstep(20.0, 23.0, v));
        return vec4f((i - row * 6.0 - 2.5) * 2.65, (row - 1.0) * 4.6, 1.15 + show * (0.6 + 1.16 * lit), 0.08 + show * (0.26 + 0.66 * lit));
    }
    if (shape == 10.0) {
        let c: f32 = fract(t * 0.6);
        let s: f32 = smoothstep(0.0, 0.55, c) - smoothstep(0.6, 1.0, c);
        let x: f32 = (i - floor(i / 8.0) * 8.0 - 3.5) * 1.95;
        let y: f32 = 5.9 - 4.25 * s + x * x * 0.026 * s;
        return vec4f(x * (1.0 - 0.12 * s), select(y, -y, i < 8.0), 1.7 + 0.9 * s, 0.34 + 0.55 * s);
    }
    if (shape == 11.0) {
        let h: f32 = floor(i / 8.0);
        let k: f32 = (i - h * 8.0) / 7.0;
        let period: f32 = 2.0 * fract(t * 0.375);
        let angle: f32 = (floor(period) + smoothstep(0.05, 0.82, fract(period)) + h - 0.5) * tau * 0.5 + k * 2.35;
        return vec4f(orbit(angle) * 5.5, 1.0 + 1.9 * k * k, 0.07 + 0.83 * k * k);
    }
    if (shape == 12.0) {
        let knee: vec2f = vec2f(-1.6, 3.8);
        if (i < 5.0) { return vec4f(mix(vec2f(-5.4, 0.5), knee, i / 5.0), 2.1, 0.34); }
        return vec4f(mix(knee, vec2f(5.4, -3.9), (i - 5.0) / 10.0), 2.1, 0.34);
    }
    let x: f32 = (i - floor(i / 8.0) * 8.0 - 3.5) * 1.2;
    return vec4f(x, select(x, -x, i < 8.0), 2.1, 0.34);
}

fn fly(a: vec4f, b: vec4f, shape: f32, i: f32, progress: f32) -> vec4f {
    let k: f32 = smoothstep(0.0, 1.0, 1.45 * progress - 0.45 * fract(i * 0.4375));
    let bow: f32 = 4.0 * k * (1.0 - k);
    var bend: vec2f = orbit(i * 2.4) * 1.8;
    if (shape == 12.0) { bend = a.xy * 0.45; }
    if (shape == 13.0) { bend = vec2f(bend.x * 0.35, -2.6); }
    return mix(a, b, k) + vec4f(bend, 0.0, 0.22) * bow;
}

fn ramp(ink: vec4f, phase: f32, light: f32) -> vec4f {
    let q: f32 = min(3.0, 3.0 * light);
    var deep: vec3f = ink.rgb * 0.17;
    var pale: vec3f = mix(ink.rgb, vec3f(ink.a), 0.3);
    var bright: vec3f = mix(ink.rgb, vec3f(ink.a), 0.9);
    if (phase < 0.0) {
        deep = mix(ink.rgb, vec3f(ink.a), 0.46);
        pale = ink.rgb * 0.5;
        bright = ink.rgb * 0.12;
    }
    let shade: vec3f = mix(mix(deep, ink.rgb, min(q, 1.0)), mix(pale, bright, max(q - 2.0, 0.0)), clamp(q - 1.0, 0.0, 1.0));
    return vec4f(shade, ink.a);
}

fn crater(n: vec3f, longitude: f32, latitude: f32, rim: f32) -> f32 {
    let v: vec2f = orbit(latitude);
    let at: vec2f = orbit(longitude) * v.x;
    return 1.0 - 0.42 * smoothstep(rim, rim + 0.05, dot(n, vec3f(at.y, v.y, at.x)));
}

fn moon(p: vec2f, scale: f32, t: f32, ink: vec4f, phase: f32, encoded: bool) -> vec4f {
    let r: f32 = 0.43 * 16.0;
    let d: f32 = length(p);
    let edge: f32 = clamp(0.5 + (r - d) * scale, 0.0, 1.0);
    if (edge <= 0.0) { return vec4f(0.0); }
    let xy: vec2f = p / max(r, d);
    let n: vec3f = vec3f(xy, sqrt(max(1.0 - dot(xy, xy), 0.0)));
    let sun: vec2f = orbit(6.28318531 * fract(t / 6.0));
    let diffuse: f32 = dot(n, normalize(vec3f(sun.y, -0.32, sun.x)));
    let spin: f32 = 6.28318531 * fract(t / 18.0);
    var lit: f32 = smoothstep(-0.12, 0.42, diffuse) * (0.55 + 0.4 * max(diffuse, 0.0));
    lit *= crater(n, spin, 0.25, 0.9) * crater(n, spin + 1.9, -0.45, 0.93);
    lit *= crater(n, spin + 3.4, 0.35, 0.88) * crater(n, spin + 4.8, -0.2, 0.92);
    var shadow: vec3f = ink.rgb * select(vec3f(0.21, 0.21, 0.275), vec3f(0.46, 0.48, 0.56), encoded);
    if (phase < 0.0) {
        shadow = mix(ink.rgb, vec3f(ink.a), select(vec3f(0.47, 0.52, 0.63), vec3f(0.667), encoded));
    }
    let sunlit: vec4f = ramp(ink, phase, 0.1 + 0.9 * lit);
    return mix(vec4f(shadow, ink.a), sunlit, smoothstep(0.0, 0.26, lit)) * edge;
}

fn disc(start: f32, shape: f32, progress: f32) -> f32 {
    if (shape == 1.0) { return mix(start, 1.0, smoothstep(2.0, 3.0, progress * 3.0)); }
    return start * (1.0 - smoothstep(0.0, 1.0, progress * 3.0));
}

fn grains(p: vec2f, scale: f32, data: vec4f, ink: vec4f, clock_s: f32, encoded: bool) -> vec4f {
    let t: f32 = clock_s + abs(data.w);
    let before: f32 = floor(data.x / 65536.0);
    let prior: f32 = floor(data.x / 256.0) - 256.0 * before;
    let shape: f32 = data.x - floor(data.x / 256.0) * 256.0;
    var amount: f32 = select(0.0, 1.0, shape == 1.0);
    if (data.y < 1.0) {
        let start: f32 = disc(select(0.0, 1.0, before == 1.0), prior, data.z);
        amount = disc(start, shape, data.y);
    }
    var surface: vec4f = vec4f(0.0);
    if (amount > 0.0) {
        surface = moon(p, scale, t, ink, data.w, encoded);
        if (amount == 1.0) { return surface; }
    }
    let first: f32 = select(select(0.0, 1.0, data.z >= 1.0), 2.0, data.y >= 1.0);
    var coverage: f32 = 0.0;
    var light: f32 = 0.0;
    for (var i: f32 = 0.0; i < 16.0; i += 1.0) {
        var g: vec4f = vec4f(0.0);
        for (var j: f32 = first; j <= 2.0; j += 1.0) {
            let which: f32 = select(select(before, prior, j == 1.0), shape, j == 2.0);
            let next: vec4f = grain(which, i, t);
            if (j == first) { g = next; }
            else { g = fly(g, next, which, i, select(data.z, data.y, j == 2.0)); }
        }
        let a: f32 = clamp(0.5 + scale * (0.5 * g.z - length(p - g.xy)), 0.0, min(1.0, g.z * scale));
        coverage = max(coverage, a);
        light = max(light, g.w * a);
    }
    let dots: vec4f = ramp(ink, data.w, light / max(coverage, 0.00001)) * coverage;
    return mix(dots, surface, amount);
}
