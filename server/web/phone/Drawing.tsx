import { useEffect, useRef, useState } from "react";

/**
 * The drawing of an exercise, moving as in the app: see Sprites.kt and Drawing.kt. The strips are made by
 * art/animate.py out of RepDB, and the server only hands out the ones in `src/shown.ts`.
 */
export const FRAME = 128;
const STEP = 90;
const HOLD = 540;
/** @property floor how many rows from the top the ground is. */
type Strip = { image: HTMLImageElement; frames: number; floor: number };

/** Which frame shows after so long: there and back, with a rest at both ends. Two poses only take turns. */
export function frameAt(millis: number, frames: number) {
  if (frames < 2) return 0;
  const hold = frames === 2 ? 1000 : HOLD;
  const way = (frames - 2) * STEP;
  const at = millis % (2 * (hold + way));
  if (at < hold) return 0;
  if (at < hold + way) return 1 + Math.trunc((at - hold) / STEP);
  if (at < 2 * hold + way) return frames - 1;
  return frames - 2 - Math.trunc((at - 2 * hold - way) / STEP);
}

/** The ones that came already. One that failed is asked for again the next time. */
const strips = new Map<string, Strip>();
async function load(id: string): Promise<Strip | null> {
  const kept = strips.get(id);
  if (kept) return kept;
  const image = new Image();
  image.src = `/desenhos/${id}.png`;
  try {
    await image.decode();
  } catch {
    return null;
  }
  const { naturalWidth: w, naturalHeight: h } = image;
  if (h !== FRAME || !w || w % FRAME) return null;
  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  const context = canvas.getContext("2d", { willReadFrequently: true })!;
  context.drawImage(image, 0, 0);
  const last = context.getImageData(0, 0, w, h).data.findLastIndex((value, i) => i % 4 === 3 && value > 0);
  const strip = { image, frames: w / FRAME, floor: last < 0 ? FRAME : Math.floor(last / 4 / w) + 1 };
  strips.set(id, strip);
  return strip;
}

/** The drawing of an exercise, nothing yet while it comes, or null when there is none. */
export function useStrip(id: string | undefined): Strip | null | undefined {
  const [got, setGot] = useState<{ id: string; strip: Strip | null }>();
  useEffect(() => {
    if (!id) return;
    let gone = false;
    load(id).then((strip) => !gone && setGot({ id, strip }));
    return () => {
      gone = true;
    };
  }, [id]);
  return got && got.id === id ? got.strip : undefined;
}

/** Only moves while on screen, and holds the peak for whoever asked the system for less motion. */
export function Drawing({ strip: { image, frames, floor } }: { strip: Strip }) {
  const canvas = useRef<HTMLCanvasElement>(null);
  useEffect(() => {
    const element = canvas.current!;
    const context = element.getContext("2d")!;
    const calm = matchMedia("(prefers-reduced-motion: reduce)");
    let timer = 0;
    let visible = false;
    let millis = 0;
    let shown = -1;
    function show() {
      const frame = calm.matches ? frames - 1 : frameAt(millis, frames);
      if (frame === shown) return;
      shown = frame;
      context.clearRect(0, 0, FRAME, FRAME);
      // Whatever its size, it stands on the bottom of its box.
      context.drawImage(image, frame * FRAME, 0, FRAME, floor, 0, FRAME - floor, FRAME, floor);
    }
    function play() {
      clearInterval(timer);
      show();
      if (visible && !calm.matches && frames > 1)
        timer = window.setInterval(() => {
          millis += STEP;
          show();
        }, STEP);
    }
    const seen = new IntersectionObserver(([entry]) => {
      visible = !!entry?.isIntersecting;
      play();
    });
    show();
    seen.observe(element);
    calm.addEventListener("change", play);
    return () => {
      clearInterval(timer);
      seen.disconnect();
      calm.removeEventListener("change", play);
    };
  }, [image, frames, floor]);
  return <canvas ref={canvas} className="moves" width={FRAME} height={FRAME} aria-hidden="true" />;
}
