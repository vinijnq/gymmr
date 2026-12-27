import { type PointerEvent, useEffect, useRef, useState } from "react";
import { equipment, type EquipmentId } from "./equipment";
import layers from "./layers.json";
import { useGym } from "./theme";

type View = "wide" | "tall";
type Box = [left: number, top: number, width: number, height: number];
type Layer = { model: string; item: Box; shade: Box; spot: [x: number, y: number] };
const views = layers as unknown as Record<View, { ratio: number; items: Layer[] }>;
const idOf = Object.fromEntries(equipment.map(({ id, model }) => [model, id])) as Record<string, EquipmentId>;
const nameOf = Object.fromEntries(equipment.map(({ id, name }) => [id, name])) as Record<EquipmentId, string>;

const place = ([left, top, width, height]: Box) => ({ left: left + "%", top: top + "%", width: width + "%", height: height + "%" });

/** Whether a point of the picture belongs to the equipment, and not to the air around it. */
class Outline {
  private pixels?: ImageData;
  constructor(image: HTMLImageElement) {
    const canvas = document.createElement("canvas");
    canvas.width = Math.max(1, Math.round(image.naturalWidth / 4));
    canvas.height = Math.max(1, Math.round(image.naturalHeight / 4));
    const context = canvas.getContext("2d", { willReadFrequently: true });
    context?.drawImage(image, 0, 0, canvas.width, canvas.height);
    this.pixels = context?.getImageData(0, 0, canvas.width, canvas.height);
  }
  /** Thin tubes are hard to hit, so a little around them counts too. */
  has(x: number, y: number) {
    const { data, width, height } = this.pixels ?? { data: [], width: 0, height: 0 };
    for (let dy = -3; dy <= 3; dy++)
      for (let dx = -3; dx <= 3; dx++) {
        const px = Math.round(x * width) + dx;
        const py = Math.round(y * height) + dy;
        if (px >= 0 && py >= 0 && px < width && py < height && data[(py * width + px) * 4 + 3]! > 90) return true;
      }
    return false;
  }
}

/**
 * The room: one picture of it empty, and for each piece of equipment its shadow, itself and its upholstery.
 * Everything was rendered with the same light, so putting one over the other looks like one photo.
 */
export function Stage(props: { room: EquipmentId[]; pointed?: EquipmentId; point: (id?: EquipmentId) => void; toggle: (id: EquipmentId) => void }) {
  const [view, setView] = useState<View>();
  useEffect(() => {
    const narrow = matchMedia("(max-width: 899px)");
    const pick = () => setView(narrow.matches ? "tall" : "wide");
    pick();
    narrow.addEventListener("change", pick);
    return () => narrow.removeEventListener("change", pick);
  }, []);
  const { gym } = useGym();
  return (
    <div className="stage">
      <div className="photo">
        <picture>
          <source media="(max-width: 899px)" srcSet="/assets/tall-room.webp" width="1080" height="1218" />
          <img src="/assets/wide-room.webp" alt="Sala de musculação com piso de borracha, parede clara e luz do dia" width="2000" height="1000" fetchPriority="high" />
        </picture>
        <span className={"lettering" + (gym.name.trim().length > 14 ? " long" : "")} aria-hidden="true">
          {gym.name.trim() || "Sua academia"}
        </span>
        {view && <Pieces key={view} view={view} {...props} />}
      </div>
    </div>
  );
}

function Pieces({ view, room, pointed, point, toggle }: { view: View } & Parameters<typeof Stage>[0]) {
  const { items } = views[view];
  const outlines = useRef(new Map<EquipmentId, Outline>());
  // What is in the room comes first. The rest is fetched while nobody is waiting for it.
  const [all, setAll] = useState(false);
  useEffect(() => {
    const later = setTimeout(() => setAll(true), 1200);
    return () => clearTimeout(later);
  }, []);
  const wanted = items.filter(({ model }) => all || room.includes(idOf[model]!));
  const file = (model: string, part: string) => `/assets/${view}-${model}-${part}.webp`;

  function under(event: PointerEvent) {
    const area = event.currentTarget.getBoundingClientRect();
    const x = ((event.clientX - area.left) / area.width) * 100;
    const y = ((event.clientY - area.top) / area.height) * 100;
    for (const { model, item } of [...items].reverse()) {
      const id = idOf[model]!;
      if (room.includes(id) && outlines.current.get(id)?.has((x - item[0]) / item[2], (y - item[1]) / item[3])) return id;
    }
  }
  const label = pointed && items.find(({ model }) => idOf[model] === pointed);
  return (
    <div
      className={pointed ? "pieces pointing" : "pieces"}
      onPointerMove={(event) => {
        if (event.pointerType === "mouse" && event.target === event.currentTarget) point(under(event));
      }}
      onPointerLeave={() => point(undefined)}
      onClick={(event) => {
        const id = event.target === event.currentTarget && under(event as unknown as PointerEvent);
        if (id) toggle(id);
      }}
    >
      {wanted.map(({ model, shade }) => (
        <img key={model} className="shade" data-on={room.includes(idOf[model]!)} src={file(model, "shade")} style={place(shade)} alt="" />
      ))}
      {wanted.map(({ model, item }) => {
        const id = idOf[model]!;
        return (
          <div key={model} className="piece" data-on={room.includes(id)} data-pointed={pointed === id} style={place(item)}>
            <img src={file(model, "item")} alt="" onLoad={(event) => outlines.current.set(id, new Outline(event.currentTarget))} />
            <i className="tint" style={{ maskImage: `url(${file(model, "tint")})` }} />
          </div>
        );
      })}
      {items.map(({ model, spot }) => {
        const id = idOf[model]!;
        return (
          !room.includes(id) && (
            <button
              key={model}
              className="spot"
              tabIndex={-1}
              aria-hidden="true"
              data-pointed={pointed === id}
              style={{ left: spot[0] + "%", top: spot[1] + "%" }}
              onClick={() => toggle(id)}
              onPointerEnter={(event) => event.pointerType === "mouse" && point(id)}
              onPointerLeave={() => point(undefined)}
            />
          )
        );
      })}
      {label && (
        <span className="tag" aria-hidden="true" style={{ left: label.item[0] + label.item[2] / 2 + "%", top: label.item[1] + "%" }}>
          {nameOf[pointed]}
        </span>
      )}
    </div>
  );
}
