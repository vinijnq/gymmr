import { useEffect, useRef } from "react";
import { Pen } from "./pen";

/** Prepares a picture of a given size and returns what paints each frame of it. */
export type Picture = (w: number, h: number) => (pen: Pen, frame: number) => void;

/**
 * A canvas of square pixels that fills its box. It only moves while on screen, and stays still
 * for whoever asked the system for less motion.
 * @param size of one square in CSS pixels. Without it, the style sheet's --pixel.
 * @param across how many squares wide it is, whatever its size.
 */
export function Pixels({
  picture,
  size,
  across,
  millis = 80,
  className,
  again,
}: {
  picture: Picture;
  size?: number;
  across?: number;
  millis?: number;
  className?: string;
  /** Paints once more when it changes, even while nothing moves. */
  again?: unknown;
}) {
  const canvas = useRef<HTMLCanvasElement>(null);
  const repaint = useRef(() => {});
  useEffect(() => {
    const element = canvas.current!;
    const context = element.getContext("2d")!;
    const calm = matchMedia("(prefers-reduced-motion: reduce)");
    let pen: Pen | undefined;
    let paint: ReturnType<Picture> | undefined;
    let frame = 0;
    let timer = 0;
    let visible = false;
    function show() {
      if (!pen || !paint) return;
      paint(pen, frame);
      context.putImageData(pen.image, 0, 0);
    }
    repaint.current = show;
    function play() {
      clearInterval(timer);
      timer = 0;
      if (visible && millis && !calm.matches)
        timer = window.setInterval(() => {
          frame++;
          show();
        }, millis);
    }
    const resized = new ResizeObserver(() => {
      const { width, height } = element.getBoundingClientRect();
      if (!width || !height) return;
      const side = across ? width / across : (size ?? (parseFloat(getComputedStyle(element).getPropertyValue("--pixel")) || 4));
      const w = Math.max(1, Math.round(width / side));
      const h = Math.max(1, Math.round(height / side));
      if (pen?.w === w && pen.h === h) return;
      element.width = w;
      element.height = h;
      pen = new Pen(w, h);
      paint = picture(w, h);
      show();
    });
    resized.observe(element);
    const seen = new IntersectionObserver(([entry]) => {
      visible = !!entry?.isIntersecting;
      play();
    });
    seen.observe(element);
    calm.addEventListener("change", play);
    return () => {
      clearInterval(timer);
      resized.disconnect();
      seen.disconnect();
      calm.removeEventListener("change", play);
    };
  }, [picture, size, across, millis]);
  useEffect(() => repaint.current(), [again]);
  return <canvas ref={canvas} className={"pixels " + (className ?? "")} aria-hidden="true" />;
}
