import {
  AdditiveBlending, AmbientLight, BoxGeometry, CanvasTexture, Color, DirectionalLight, Group, HemisphereLight, Mesh,
  MeshBasicMaterial, MeshStandardMaterial, NearestFilter, NeutralToneMapping, type Object3D, PerspectiveCamera, PlaneGeometry, PMREMGenerator, Raycaster,
  RepeatWrapping, Scene, SRGBColorSpace, TextureLoader, Vector2, Vector3, WebGLRenderer,
} from "three";
import { OrbitControls } from "three/addons/controls/OrbitControls.js";
import { RoomEnvironment } from "three/addons/environments/RoomEnvironment.js";
import { MeshoptDecoder } from "three/addons/libs/meshopt_decoder.module.js";
import { GLTFLoader } from "three/addons/loaders/GLTFLoader.js";
import { type Equipment, type EquipmentId, equipment } from "./equipment";
import { landscape, sceneOf } from "./landscape";
import { LETTER_HEIGHT, twoLines, write } from "./letters";
import { Pen } from "./pen";
import { mix, paint } from "./theme";

/** Where each baked shadow lies: middle x, floor, middle z and half its side. From assets/equipment/shadows.json. */
const shadows: Record<Equipment["model"], [number, number, number, number]> = {
  barbell: [0, 0.0001, 0.31, 1.485], bench: [-0.01, 0, -0.057, 0.8815], crossover: [0, -0.0001, 0, 2.7148],
  dumbbells: [0, 0, 0.0597, 1.3044], elliptical: [0, -0.002, 0.05, 0.9612], exercise_bike: [0, -0.002, 0, 0.7317],
  lat_pulldown: [0, 0, -0.0115, 1.0429], leg_curl: [0, 0, -0.044, 1.4661], leg_extension: [0.189, 0, 0.025, 0.7574],
  leg_press: [0, 0, -0.1004, 1.4023], pull_up_bar: [0, 0, -0.03, 1.4325], rack: [0, 0, 0.0422, 1.485],
  rower: [0, 0, -0.0241, 1.5199], treadmill: [0, 0, 0.035, 1.2083],
};
const WIDTH = 13;
const DEPTH = 9.4;
const HEIGHT = 4.3;

function canvasTexture(w: number, h: number, draw: (context: CanvasRenderingContext2D) => void) {
  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  draw(canvas.getContext("2d")!);
  const texture = new CanvasTexture(canvas);
  texture.colorSpace = SRGBColorSpace;
  texture.anisotropy = 8;
  return texture;
}

type Slot = { item: Equipment; group: Group; pad: Mesh<PlaneGeometry, MeshBasicMaterial>; hit: Mesh; model?: Object3D; loading?: boolean; wanted: boolean; since: number };

/** The room itself. It draws only when something changes, so it costs nothing while nobody touches it. */
export function openRoom(canvas: HTMLCanvasElement, events: { toggle: (id: EquipmentId) => void; point: (name: string, x: number, y: number) => void; fail: (name: string) => void }) {
  const renderer = new WebGLRenderer({ canvas, antialias: true, powerPreference: "low-power" });
  renderer.toneMapping = NeutralToneMapping;
  renderer.toneMappingExposure = 0.92;
  const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
  const scene = new Scene();
  const generator = new PMREMGenerator(renderer);
  scene.environment = generator.fromScene(new RoomEnvironment(), 0.04).texture;
  scene.environmentIntensity = 0.55;
  const camera = new PerspectiveCamera(34, 1, 0.1, 80);
  scene.add(new HemisphereLight(0xfff1dc, 0x4a3a5c, 1.1), new AmbientLight(0xffffff, 0.25));
  const sunlight = new DirectionalLight(0xffe2b8, 1.9);
  sunlight.position.set(4, 7, 6);
  scene.add(sunlight);

  // ---- the room ----
  const wallPaint = new MeshStandardMaterial({ roughness: 0.95, envMapIntensity: 0.3 });
  const sidePaint = wallPaint.clone();
  const trim = new MeshStandardMaterial({ color: 0x24143d, roughness: 0.7 });
  const box = (w: number, h: number, d: number, x: number, y: number, z: number, material: MeshStandardMaterial) => {
    const mesh = new Mesh(new BoxGeometry(w, h, d), material);
    mesh.position.set(x, y, z);
    scene.add(mesh);
    return mesh;
  };
  const rubber = canvasTexture(256, 256, (context) => {
    context.fillStyle = "#3a3344";
    context.fillRect(0, 0, 256, 256);
    let seed = 7;
    for (let i = 0; i < 520; i++) {
      seed = (seed * 16807) % 2147483647;
      context.fillStyle = ["#4b4258", "#2f2939", "#5a4f69", "#443b50"][seed % 4]!;
      context.fillRect((seed >> 4) % 256, (seed >> 13) % 256, 2, 2);
    }
    context.strokeStyle = "#2b2534";
    context.strokeRect(0, 0, 256, 256);
  });
  rubber.wrapS = rubber.wrapT = RepeatWrapping;
  rubber.repeat.set(WIDTH, DEPTH);
  box(WIDTH, 0.3, DEPTH, 0, -0.15, 0, new MeshStandardMaterial({ map: rubber, roughness: 0.9, envMapIntensity: 0.4 }));
  const back = -DEPTH / 2;
  box(WIDTH + 0.5, HEIGHT + 0.3, 0.25, -0.125, HEIGHT / 2 - 0.15, back - 0.125, wallPaint);
  box(0.25, HEIGHT + 0.3, DEPTH, -WIDTH / 2 - 0.125, HEIGHT / 2 - 0.15, 0, sidePaint);
  box(WIDTH, 0.16, 0.05, 0, 0.08, back + 0.02, trim);
  box(0.05, 0.16, DEPTH, -WIDTH / 2 + 0.02, 0.08, 0, trim);

  // A window with the app's own scenery in it, and the name over it.
  const view = new Mesh(new PlaneGeometry(1, 1), new MeshBasicMaterial({ toneMapped: false }));
  view.scale.set(DEPTH - 1.6, 2.3, 1);
  view.position.set(-WIDTH / 2 + 0.03, 1.95, 0.1);
  view.rotation.y = Math.PI / 2;
  scene.add(view);
  const frameAt = (z: number) => box(0.1, 2.44, 0.09, -WIDTH / 2 + 0.05, 1.95, 0.1 + z, trim);
  const reach = (DEPTH - 1.6) / 2;
  [-reach, -reach / 3, reach / 3, reach].forEach(frameAt);
  for (const y of [0.78, 3.12]) box(0.1, 0.09, DEPTH - 1.5, -WIDTH / 2 + 0.05, y, 0.1, trim);
  // The low sun comes in through it and lies on the floor.
  const beam = new Mesh(
    new PlaneGeometry(1, 1),
    new MeshBasicMaterial({ map: beams(), transparent: true, blending: AdditiveBlending, depthWrite: false, toneMapped: false, opacity: 0.5 }),
  );
  beam.rotation.x = -Math.PI / 2;
  beam.scale.set(7.4, DEPTH - 1, 1);
  beam.position.set(-WIDTH / 2 + 4.1, 0.004, 0.1);
  scene.add(beam);
  const board = new Mesh(new PlaneGeometry(1, 1), new MeshBasicMaterial({ toneMapped: false }));
  board.position.set(0, 3.22, back + 0.06);
  scene.add(board);

  // ---- the equipment ----
  const slots = equipment.map((item): Slot => {
    const group = new Group();
    group.position.set(item.x, 0, item.z);
    group.rotation.y = item.turn;
    const pad = new Mesh(
      new PlaneGeometry(item.w, item.d),
      new MeshBasicMaterial({ transparent: true, depthWrite: false, toneMapped: false, map: outline(item.w, item.d), opacity: 0.55 }),
    );
    pad.rotation.x = -Math.PI / 2;
    pad.position.y = 0.012;
    const hit = new Mesh(new BoxGeometry(item.w, 0.5, item.d), new MeshBasicMaterial({ visible: false }));
    hit.position.y = 0.25;
    group.add(pad, hit);
    scene.add(group);
    return { item, group, pad, hit, wanted: false, since: 0 };
  });

  const loader = new GLTFLoader();
  loader.setMeshoptDecoder(MeshoptDecoder);
  const pictures = new TextureLoader();
  async function load(slot: Slot) {
    if (slot.model || slot.loading) return;
    slot.loading = true;
    const { model } = slot.item;
    try {
      const [gltf, dark] = await Promise.all([loader.loadAsync(`/assets/${model}.glb`), pictures.loadAsync(`/assets/${model}_shadow.png`)]);
      if (closed) return;
      const [x, floor, z, half] = shadows[model];
      const shadow = new Mesh(
        new PlaneGeometry(half * 2, half * 2),
        new MeshBasicMaterial({ map: dark, transparent: true, depthWrite: false, toneMapped: false }),
      );
      shadow.rotation.x = -Math.PI / 2;
      shadow.position.set(x, floor + 0.006, z);
      const body = new Group();
      body.add(gltf.scene);
      slot.model = new Group().add(shadow, body);
      slot.model.userData.body = body;
      slot.model.visible = false;
      slot.group.add(slot.model);
      slot.hit.scale.y = 3.4;
      slot.hit.position.y = 0.85;
      if (slot.wanted) arrive(slot);
      draw();
    } catch {
      if (!closed && slot.wanted) events.fail(slot.item.name);
    } finally {
      slot.loading = false;
    }
  }
  function arrive(slot: Slot) {
    if (!slot.model) return;
    slot.model.visible = true;
    slot.since = performance.now();
    draw();
  }

  // ---- looking around ----
  const controls = new OrbitControls(camera, canvas);
  controls.enablePan = false;
  controls.enableZoom = false;
  controls.enableDamping = !calm;
  controls.dampingFactor = 0.08;
  controls.minPolarAngle = 0.75;
  controls.maxPolarAngle = 1.36;
  controls.minAzimuthAngle = -0.12;
  controls.maxAzimuthAngle = 1.25;
  // One finger up and down still scrolls the page.
  canvas.style.touchAction = "pan-y";
  controls.addEventListener("change", () => draw());

  function frameRoom() {
    const { clientWidth: w, clientHeight: h } = canvas;
    if (!w || !h) return;
    renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    // The whole floor fits, whatever the shape of the screen.
    const wide = camera.aspect > 1.15;
    controls.target.set(wide ? 0.1 : -0.2, wide ? 1.05 : 0.9, wide ? 0 : 0.2);
    const away = wide ? Math.max(20, 35 / camera.aspect) : 21 / Math.min(1, camera.aspect * 1.05);
    camera.position.copy(controls.target).add(new Vector3().setFromSphericalCoords(away, wide ? 1.08 : 0.98, 0.5));
    // Leaves the left of a wide screen to the words.
    if (wide) camera.setViewOffset(w, h, -w * 0.15, 0, w, h);
    else camera.clearViewOffset();
    camera.updateProjectionMatrix();
    controls.update();
    draw();
  }

  let queued = 0;
  let closed = false;
  function draw() {
    if (!queued && !closed) queued = requestAnimationFrame(render);
  }
  function render(now: number) {
    queued = 0;
    let moving = controls.update();
    for (const slot of slots) {
      const here = slot.wanted && !!slot.model;
      slot.pad.visible = !here;
      if (slot.model) slot.model.visible = here;
      if (!here) continue;
      const t = calm ? 1 : Math.min(1, (now - slot.since) / 420);
      // It lands: down fast, then the smallest bounce.
      const fall = t < 0.6 ? 1 - (t / 0.6) ** 2 : Math.sin(((t - 0.6) / 0.4) * Math.PI) * 0.06;
      (slot.model!.userData.body as Group).position.y = fall * 1.1;
      if (t < 1) moving = true;
    }
    renderer.render(scene, camera);
    if (moving) draw();
  }
  const resized = new ResizeObserver(frameRoom);
  resized.observe(canvas);

  // ---- touching ----
  const ray = new Raycaster();
  const spot = new Vector2();
  let down: [number, number] | null = null;
  function under(event: PointerEvent) {
    const area = canvas.getBoundingClientRect();
    spot.set(((event.clientX - area.left) / area.width) * 2 - 1, 1 - ((event.clientY - area.top) / area.height) * 2);
    ray.setFromCamera(spot, camera);
    const hits = ray.intersectObjects(slots.map((slot) => slot.hit));
    return slots.find((slot) => slot.hit === hits[0]?.object);
  }
  let hovered: Slot | undefined;
  function hover(slot: Slot | undefined, x = 0, y = 0) {
    if (slot !== hovered) {
      if (hovered) hovered.pad.material.opacity = 0.55;
      if (slot) slot.pad.material.opacity = 1;
      hovered = slot;
      draw();
    }
    canvas.style.cursor = slot ? "pointer" : "grab";
    events.point(slot ? slot.item.name : "", x, y);
  }
  const move = (event: PointerEvent) => {
    if (event.pointerType === "touch" || event.buttons) return;
    const area = canvas.getBoundingClientRect();
    hover(under(event), event.clientX - area.left, event.clientY - area.top);
  };
  const press = (event: PointerEvent) => (down = [event.clientX, event.clientY]);
  const release = (event: PointerEvent) => {
    if (down && Math.hypot(event.clientX - down[0], event.clientY - down[1]) < 7) {
      const slot = under(event);
      if (slot) events.toggle(slot.item.id);
    }
    down = null;
  };
  const leave = () => hover(undefined);
  canvas.addEventListener("pointermove", move);
  canvas.addEventListener("pointerdown", press);
  canvas.addEventListener("pointerup", release);
  canvas.addEventListener("pointerleave", leave);

  return {
    place(room: readonly EquipmentId[]) {
      for (const slot of slots) {
        const wanted = room.includes(slot.item.id);
        if (wanted === slot.wanted) continue;
        slot.wanted = wanted;
        if (wanted && slot.model) arrive(slot);
        else if (wanted) void load(slot);
      }
      draw();
    },
    dress(color: string, name: string) {
      const { wall } = paint(color);
      wallPaint.color = new Color(mix(wall, "#24143d", 0.03));
      sidePaint.color = new Color(mix(wall, "#24143d", 0.1));
      scene.background = new Color(wall);
      view.material.map?.dispose();
      view.material.map = scenery(color);
      view.material.needsUpdate = true;
      board.material.map?.dispose();
      const { texture, w, h } = lettering(name);
      board.material.map = texture;
      board.material.needsUpdate = true;
      const scale = Math.min(7.6 / w, 1.35 / h);
      board.scale.set(w * scale, h * scale, 1);
      draw();
    },
    close() {
      closed = true;
      cancelAnimationFrame(queued);
      resized.disconnect();
      controls.dispose();
      canvas.removeEventListener("pointermove", move);
      canvas.removeEventListener("pointerdown", press);
      canvas.removeEventListener("pointerup", release);
      canvas.removeEventListener("pointerleave", leave);
      generator.dispose();
      renderer.dispose();
    },
  };
}

/** The light of three panes, slanted by the hour and fading as it goes. */
function beams() {
  return canvasTexture(370, 420, (context) => {
    const light = context.createLinearGradient(0, 0, 370, 0);
    light.addColorStop(0, "#ffb765");
    light.addColorStop(1, "#ffb76500");
    context.fillStyle = light;
    for (let pane = 0; pane < 3; pane++) {
      const y = 12 + pane * 112;
      context.beginPath();
      context.moveTo(0, y);
      context.lineTo(370, y + 70);
      context.lineTo(370, y + 172);
      context.lineTo(0, y + 102);
      context.fill();
    }
  });
}

/** Where something can go: a taped rectangle on the floor. */
function outline(w: number, d: number) {
  const scale = 96;
  return canvasTexture(Math.round(w * scale), Math.round(d * scale), (context) => {
    const { width, height } = context.canvas;
    context.strokeStyle = context.fillStyle = "#ffe9a8";
    context.lineWidth = 6;
    context.setLineDash([22, 16]);
    context.strokeRect(6, 6, width - 12, height - 12);
    context.fillRect(width / 2 - 4, height / 2 - 20, 8, 40);
    context.fillRect(width / 2 - 20, height / 2 - 4, 40, 8);
  });
}

function scenery(color: string) {
  const [w, h] = [312, 92];
  const pen = new Pen(w, h);
  landscape(sceneOf(color), w, h, null)(pen, 0, 0.7, 0);
  const texture = canvasTexture(w, h, (context) => context.putImageData(pen.image, 0, 0));
  texture.magFilter = NearestFilter;
  return texture;
}

function lettering(name: string) {
  const lines = (name.length > 13 ? twoLines(name) : [name]).map(write);
  const side = 8;
  const w = Math.max(...lines.map((line) => line.width)) + 18;
  const h = lines.length * LETTER_HEIGHT + 8;
  const texture = canvasTexture(w * side, h * side, (context) => {
    context.fillStyle = "#24143d";
    context.fillRect(0, 0, w * side, h * side);
    context.scale(side, side);
    context.fillStyle = "#ffe9a8";
    lines.forEach((line, i) => {
      context.save();
      context.translate(Math.floor((w - line.width) / 2), 3 + i * LETTER_HEIGHT);
      context.fill(new Path2D(line.path));
      context.restore();
    });
  });
  return { texture, w, h };
}
