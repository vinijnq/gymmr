import { useContext, useEffect, useRef, useState, type ReactNode } from "react";
import { appColors } from "../theme";
import { Brand } from "./parts";

/**
 * A phone with a screen that works, in the colors of the gym around it, if there is one. The screen is measured in the units of Android: 411 across, whatever its size here.
 *
 * @param label what screen readers call it.
 * @param eager for the one on the first screen. The others are only put together once they are near.
 */
export function Phone({ label, eager, children }: { label: string; eager?: boolean; children: ReactNode }) {
  const box = useRef<HTMLDivElement>(null);
  const gym = useContext(Brand);
  const [near, setNear] = useState(!!eager);
  // What calls for a touch waits until there is somebody to see it.
  const [seen, setSeen] = useState(false);
  const [touched, setTouched] = useState(false);
  useEffect(() => {
    if (near) return;
    const seen = new IntersectionObserver(([entry]) => entry?.isIntersecting && setNear(true), { rootMargin: "500px" });
    seen.observe(box.current!);
    return () => seen.disconnect();
  }, [near]);
  useEffect(() => {
    const half = new IntersectionObserver(([entry]) => entry?.isIntersecting && setSeen(true), { threshold: 0.45 });
    half.observe(box.current!);
    return () => half.disconnect();
  }, []);
  return (
    <div ref={box} className="phone" role="group" aria-label={label} data-seen={seen} data-touched={touched} onPointerDown={() => setTouched(true)} onKeyDown={() => setTouched(true)}>
      <i className="keys" aria-hidden="true" />
      <div className="glass">
        <div className={gym ? "screen branded" : "screen"} data-light={gym?.light} style={gym ? appColors(gym) : undefined}>
          {near && <div className="app">{children}</div>}
          <div className="status" aria-hidden="true">
            <span>18:32</span>
            <svg viewBox="0 0 46 14">
              <path d="M7.5 13 0.6 4.6a10.6 10.6 0 0 1 13.8 0Z" />
              <rect x="22.6" y="1.6" width="20" height="10.8" rx="3" fill="none" stroke="currentColor" strokeWidth="1.3" />
              <rect x="24.6" y="3.6" width="12.6" height="6.8" rx="1.4" />
              <rect x="43.8" y="5" width="1.8" height="4" rx="0.9" />
            </svg>
          </div>
          <i className="camera" aria-hidden="true" />
          <i className="gesture" aria-hidden="true" />
        </div>
      </div>
    </div>
  );
}
