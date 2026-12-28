import { createContext, useContext, useEffect, useMemo, useRef, type ButtonHTMLAttributes, type CSSProperties, type ReactNode } from "react";
import { landscape, pose, sceneOf, scenes, type Actor, type Scene as Place, type SceneName } from "../landscape";
import { Pixels, type Picture } from "../Pixels";
import { type Gym, initials, inkOn, palette, plate } from "../theme";
import { exercises } from "./plan";

/** The gym that the app belongs to, or none for the app as it is. `Phone` puts the colors of the gym on everything in it. */
export const Brand = createContext<Gym | null>(null);
const hex = (color: number) => "#" + color.toString(16).padStart(6, "0");

/** The pictures of the gym in the place of each scene. */
const views: Record<SceneName, string> = { sunset: "low", dusk: "hero", night: "sala", valley: "sala", beach: "hero" };
type View = Place & { view?: string };
/** The colors a screen borrows from its scene, or nothing with a brand, for it has the same ones everywhere. */
export function useLook(name: SceneName) {
  const gym = useContext(Brand);
  const [color, light, cover] = [gym?.color, gym?.light, gym?.cover];
  return useMemo(() => {
    if (color) {
      // The sun keeps clear of the name of the gym. The ground stays dark with the light look, or nobody could tell who is on it.
      const place: View = { ...sceneOf(color, palette({ color, light: false }).ground), sunX: 0.62, view: views[name] };
      return { place, style: undefined, painted: cover === "ilustracao" };
    }
    const place: View = scenes[name];
    const accent = hex(place.accent);
    const style = { "--ground": hex(place.front), "--app-accent": accent, "--app-words": accent, "--app-on": "#080808" } as CSSProperties;
    return { place, style, painted: true };
  }, [color, light, cover, name]);
}

/** The line drawings of Icons.kt, on a grid of 24. */
const paths = {
  back: "M15 5 L8 12 L15 19", close: "M6 6 L18 18 M18 6 L6 18", check: "M5 12.5 L10 17.5 L19 7", send: "M12 19 V5 M6 11 L12 5 L18 11",
  undo: "M8 5 L4 9 L8 13 M4 9 H14 A5 5 0 0 1 14 19 H9", plus: "M12 5 V19 M5 12 H19", minus: "M5 12 H19",
  camera: "M4 8 H7.5 L9 5.5 H15 L16.5 8 H20 V18.5 H4 Z M12 10 A3 3 0 0 1 12 16 A3 3 0 0 1 12 10",
  unsure: "M8.5 9 A3.5 3.5 0 1 1 12 12.7 V14.2 M12 18 V18.1", list: "M9 6 H20 M9 12 H20 M9 18 H20 M4.5 6 V6.1 M4.5 12 V12.1 M4.5 18 V18.1",
};
export function Icon({ of }: { of: keyof typeof paths }) {
  return (
    <svg className="icon" viewBox="0 0 24 24" aria-hidden="true">
      <path d={paths[of]} />
    </svg>
  );
}

type Press = ButtonHTMLAttributes<HTMLButtonElement>;
const join = (...names: (string | false | undefined)[]) => names.filter(Boolean).join(" ");
/** White for the one thing to do on a screen, outlined for everything else. */
export const Button = ({ outlined, className, ...rest }: Press & { outlined?: boolean }) => <button type="button" className={join("wide", outlined && "outlined", className)} {...rest} />;
export const Chip = ({ on, className, ...rest }: Press & { on?: boolean }) => <button type="button" aria-pressed={on} className={join("chip", className)} {...rest} />;
export const Round = ({ icon, label, className, ...rest }: Press & { icon: keyof typeof paths; label: string }) => (
  <button type="button" aria-label={label} className={join("round", className)} {...rest}>
    <Icon of={icon} />
  </button>
);

/** Steps going up, and the sun they go up to. */
export function Wordmark() {
  const gym = useContext(Brand);
  if (gym) {
    const name = gym.name.trim() || "Sua academia";
    // The landscape keeps its dark sky with the light look too.
    if (gym.logo) return <Logo behind={gym.cover === "cor" ? gym.color : palette({ ...gym, light: gym.light && gym.cover !== "ilustracao" }).ground} />;
    return <b className={join("wordmark", name.length > 16 && "long")}>{name}</b>;
  }
  return (
    <b className="wordmark">
      <svg viewBox="0 0 28 28" aria-hidden="true">
        <path d="M1.4 26.6V19.6H10.4V11.2H19.3V2.8H26.6V26.6Z" fill="#f7f7f7" stroke="#f7f7f7" strokeWidth="2.8" strokeLinejoin="round" />
        <circle cx="6.2" cy="6.2" r="4.3" fill="#ff9d5c" />
      </svg>
      gymmr
    </b>
  );
}

/** The logo of the gym, with something behind it where it would get lost. */
export function Logo({ behind }: { behind: string }) {
  const logo = useContext(Brand)?.logo;
  if (!logo) return null;
  const needed = plate(logo, behind);
  const back = needed === behind ? "" : needed;
  return (
    <span className={join("own", back && "plated")} style={{ background: back || undefined }}>
      <img src={logo.src} alt="" draggable="false" />
    </span>
  );
}

/** What stands for the app among the others on the phone. */
export function AppIcon() {
  const gym = useContext(Brand)!;
  const { color } = gym;
  // Nobody could read a wide one that small, so the letters of the gym take its place.
  const logo = gym.logo && gym.logo.ratio < 2.2 ? gym.logo : null;
  // White under a logo in colors, and the color of the gym under one in black or white.
  const plain = logo && !logo.color && !logo.edge;
  const ground = logo?.edge || (logo && !plain ? "#ffffff" : color);
  const back = logo ? plate(logo, ground) || ground : color;
  return (
    <span className="app-icon" style={{ background: back, color: inkOn(back) }}>
      {logo ? <img src={logo.src} alt="" draggable="false" /> : <b>{initials(gym.name)}</b>}
    </span>
  );
}

type SceneOf = { place: View; actor: Actor; sun: number; across?: number; still?: boolean; at?: number; ceiling?: number };
/** What is at the top of a screen: the landscape of the app, or what the gym chose to have there. */
export function Scene(props: SceneOf) {
  const gym = useContext(Brand);
  if (!gym || gym.cover === "ilustracao") return <Landscape {...props} />;
  if (gym.cover === "cor")
    return (
      <span className="cover flat" aria-hidden="true">
        <b>{initials(gym.name)}</b>
      </span>
    );
  const view = props.place.view ?? "sala";
  return (
    <span className="cover" aria-hidden="true">
      {gym.cover === "foto" && gym.photo ? (
        <img src={gym.photo} alt="" draggable="false" />
      ) : (
        <span className={"scenery of-" + view}>
          <img src={`/assets/${view}.webp`} alt="" draggable="false" />
          <i style={{ maskImage: `url(/assets/${view}-tint.webp)` }} />
        </span>
      )}
    </span>
  );
}

/**
 * The landscape of the app, which is drawn and not a picture.
 * @param sun how high it stands. It goes there little by little.
 * @param across how many squares wide.
 * @param ceiling what it stays under, in the units of the screen.
 */
function Landscape({ place, actor, sun, across = 205, still, at = 0.73, ceiling = 0 }: SceneOf) {
  const goal = useRef(sun);
  const now = useRef(sun);
  goal.current = sun;
  const picture = useMemo<Picture>(
    () => (w, h) => {
      const paint = landscape(place, w, h, actor, at, (ceiling / 411) * w);
      return (pen, frame) => {
        const calm = still || matchMedia("(prefers-reduced-motion: reduce)").matches;
        now.current = calm ? goal.current : now.current + (goal.current - now.current) * 0.14;
        paint(pen, Math.trunc(frame / 2), now.current, calm ? 0.8 : pose(frame * 90));
      };
    },
    [place, actor, still, at, ceiling],
  );
  return <Pixels picture={picture} across={across} millis={still ? 0 : 90} again={sun} />;
}

/** Which light each picture is in, as in GymBackdrop.kt. */
const rooms: Record<string, string> = {
  rack: "dusk", leg_curl: "dusk", leg_extension: "dusk", leg_press: "dusk", exercise_bike: "dusk",
  pull_up_bar: "night", lat_pulldown: "night", rower: "night", barbell: "night", elliptical: "night",
};
export function Thing({ model }: { model: string }) {
  const branded = !!useContext(Brand);
  return (
    <span className={join("thing", !branded && rooms[model])}>
      <img src={`/assets/eq-${model}.webp`} alt="" width="220" height="220" loading="lazy" draggable="false" />
      {branded && <i style={{ maskImage: `url(/assets/eq-${model}-tint.webp)` }} />}
    </span>
  );
}
export const Thumb = ({ id }: { id: string }) => <Thing model={exercises[id]!.picture} />;

export function Bar({ share, parts = 1 }: { share: number; parts?: number }) {
  return (
    <span className={join("track", parts > 1 && "parts")} aria-hidden="true">
      {Array.from({ length: parts }, (_, i) => (
        <i key={i} style={{ "--share": Math.min(1, Math.max(0, share * parts - i)) } as CSSProperties} />
      ))}
    </span>
  );
}

export const Thinking = () => (
  <span className="thinking" role="status" aria-label="Pensando">
    <i />
    <i />
    <i />
  </span>
);

export const Care = () => (
  <div className="care">
    <b>Fala com um médico primeiro</b>
    <p>Procure avaliação médica antes de treinar. Se os sintomas estiverem acontecendo agora, pare e ligue 192.</p>
  </div>
);

/**
 * What goes on below the edge. A finger moves the page and not this, so that nobody gets stuck on a phone in the
 * middle of the site. A mouse can drag it, and whatever gets the focus comes into sight.
 */
export function Body({ children, className, id }: { children: ReactNode; className?: string; id?: unknown }) {
  const box = useRef<HTMLDivElement>(null);
  useEffect(() => {
    box.current!.scrollTop = 0;
  }, [id]);
  useEffect(() => {
    const element = box.current!;
    let from = 0;
    let top = 0;
    let moved = false;
    const move = (event: PointerEvent) => {
      if (Math.abs(event.clientY - from) > 5) moved = true;
      if (moved) element.scrollTop = top + from - event.clientY;
    };
    const up = () => {
      removeEventListener("pointermove", move);
      removeEventListener("pointerup", up);
    };
    const down = (event: PointerEvent) => {
      if (event.pointerType !== "mouse" || event.button) return;
      from = event.clientY;
      top = element.scrollTop;
      moved = false;
      addEventListener("pointermove", move);
      addEventListener("pointerup", up);
    };
    // Letting go after a drag is not a press.
    const click = (event: MouseEvent) => {
      if (moved && event.detail) event.stopPropagation();
      moved = false;
    };
    element.addEventListener("pointerdown", down);
    element.addEventListener("click", click, true);
    return () => {
      up();
      element.removeEventListener("pointerdown", down);
      element.removeEventListener("click", click, true);
    };
  }, []);
  return (
    <div ref={box} className={join("body", className)}>
      {children}
    </div>
  );
}

/** A question or a list under a landscape, with what to do next at the bottom. */
export function SceneScreen({ scene, actor, sun, bar, title, subtitle, footer, tall = 230, children }: {
  scene: SceneName; actor: Actor; sun: number; bar?: ReactNode; title: string; subtitle?: string; footer?: ReactNode; tall?: number; children?: ReactNode;
}) {
  const { place, style } = useLook(scene);
  return (
    <div className="face" style={style}>
      <Body id={title}>
        <div className="sky" style={{ "--tall": tall } as CSSProperties}>
          <Scene place={place} actor={actor} sun={sun} ceiling={bar && tall > 100 ? 86 : 34} />
          <div className="over">{bar}</div>
        </div>
        <div className="column arrive" key={title}>
          <h4 className="headline">{title}</h4>
          {subtitle && <p className="muted">{subtitle}</p>}
          {children}
        </div>
      </Body>
      {footer && <div className="footer">{footer}</div>}
    </div>
  );
}
