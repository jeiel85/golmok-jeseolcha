// The street seen from above: grass and road of paper, and the snow on them, laid in torn layers as high as the game says.
// v_at is the place in units (a street is 10 wide and 16.67 tall, y up); u_field holds, for every small cell, how high the snow is (r), road (g), ice (b), water (a).
#ifdef GL_ES
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
#endif
varying vec2 v_at;
uniform sampler2D u_texture; uniform sampler2D u_road; uniform sampler2D u_field; uniform sampler2D u_noise;
const vec2 SIZE = vec2(10.0, 16.6667); const vec2 CELL = vec2(1.0 / 84.0, 1.0 / 140.0); const float HIGH = 3.2;
// (Each look falls between four cells, which gives their mean: four looks here, two and one for what is farther off, do for the fifteen it would take cell by cell.)
const vec2 HALF = CELL * .55;
float snow(vec2 p) { return HIGH * .25 * (texture2D(u_field, p + HALF).r + texture2D(u_field, p - HALF).r + texture2D(u_field, p + vec2(HALF.x, -HALF.y)).r + texture2D(u_field, p + vec2(-HALF.x, HALF.y)).r); }
float near(vec2 p) { return HIGH * .5 * (texture2D(u_field, p + HALF).r + texture2D(u_field, p - HALF).r); }
void main() {
  vec3 big = texture2D(u_noise, v_at * .13).rgb; vec3 mid = texture2D(u_noise, v_at * .47).rgb; float fine = texture2D(u_noise, v_at * 1.9).b;
  vec2 p = v_at / SIZE + (mid.rg - .5) * vec2(.020, .012);
  vec4 f = texture2D(u_field, p);
  // The ground: grass; the road cut out of grey paper and laid on it, with a thin torn rim; ice; water.
  float cut = f.g + (mid.b - .5) * .16; float road = smoothstep(.47, .53, cut); float rim = smoothstep(.40, .46, cut) * (1.0 - road);
  vec3 ground = texture2D(u_texture, v_at * .21).rgb * (.90 + .16 * big.r); ground = mix(ground, vec3(.90, .87, .80), rim * .8); ground *= 1.0 - .28 * smoothstep(.22, .42, cut) * (1.0 - road) * (1.0 - rim);
  ground = mix(ground, texture2D(u_road, v_at * .21).rgb * (.92 + .14 * big.g), road);
  float ice = smoothstep(.45, .55, f.b + (mid.r - .5) * .3); float streak = smoothstep(.55, .62, texture2D(u_noise, vec2(v_at.x * .9 + v_at.y * .25, v_at.y * .12)).r); ground = mix(ground, mix(vec3(.55, .74, .84), vec3(.86, .94, .96), streak), ice * .92);
  float water = smoothstep(.45, .55, f.a + (mid.g - .5) * .2); float wave = smoothstep(.50, .54, sin(v_at.y * 9.0 + (mid.r - .5) * 9.0) * .5 + .2 * big.b); ground = mix(ground, mix(vec3(.13, .31, .55), vec3(.25, .47, .70), wave), water);
  // The snow. Light comes from the upper left; what stands higher towards it throws a shadow.
  vec2 to = vec2(-1.0, 1.25) * CELL; float h = snow(p); float up = near(p + to * 1.2); float far = HIGH * texture2D(u_field, p + to * 3.2).r;
  float rough = h + (mid.g - .5) * .34 + (fine - .5) * .07; float cover = smoothstep(.235, .285, rough) * (1.0 - water * step(h, .3));
  float shade = clamp(max(up - h, (far - h) * .62) * .62, 0.0, .56); ground *= 1.0 - shade * vec3(.95, .80, .62);
  float k = rough * 1.55; float layer = floor(k); float in_ = k - layer;
  float slope = clamp(.5 + (h - up) * .55, 0.0, 1.0);
  vec3 white = mix(vec3(.62, .72, .81), vec3(.985, .972, .945), smoothstep(.10, .62, slope)) * (.955 + .035 * min(layer, 3.0) * .4 + .055 * (fine - .5) + .03 * (big.b - .5));
  // Where a layer ends its torn edge is lighter, and just below the next one lies its shadow.
  white = mix(white, vec3(1.0, .99, .97), (1.0 - smoothstep(.0, .11, in_)) * .55 * step(.5, layer + 1.0)); white *= 1.0 - .13 * smoothstep(.74, 1.0, in_) * step(slope, .62);
  float foot = 1.0 - smoothstep(.285, .40, rough); white = mix(white, vec3(1.0, .985, .955), foot * .6);
  gl_FragColor = vec4(mix(ground, white, cover), 1.0);
}
