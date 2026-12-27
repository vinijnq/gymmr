import { useMemo } from "react";
import { LETTER_HEIGHT, twoLines, write } from "./letters";
import { cleanName, NAME_LENGTH, useGym } from "./theme";

function Lines({ lines, className }: { lines: string[]; className: string }) {
  const written = lines.map(write);
  const width = Math.max(...written.map((line) => line.width));
  return (
    <svg className={className} viewBox={`0 0 ${width} ${lines.length * LETTER_HEIGHT}`} aria-hidden="true" shapeRendering="crispEdges">
      {written.map(({ path, width: own }, i) => (
        <path key={i} d={path} transform={`translate(${Math.floor((width - own) / 2)} ${i * LETTER_HEIGHT})`} />
      ))}
    </svg>
  );
}

/** The name in lights. In one line where there is room, in two where there is not. */
export function Lettering({ name }: { name: string }) {
  const lines = useMemo(() => twoLines(name), [name]);
  return (
    <>
      <Lines lines={[name]} className={"letters one" + (lines.length > 1 ? "" : " only")} />
      {lines.length > 1 && <Lines lines={lines} className="letters two" />}
    </>
  );
}

/** The sign over the door, which is also where the owner writes the name. */
export function Sign() {
  const { gym, change } = useGym();
  return (
    <div className={gym.name.trim() ? "sign" : "sign blank"}>
      <Lettering name={gym.name.trim() || "SUA ACADEMIA"} />
      <input
        value={gym.name}
        maxLength={NAME_LENGTH}
        aria-label="Nome da sua academia"
        autoComplete="organization"
        spellCheck={false}
        enterKeyHint="done"
        onChange={(event) => change({ name: cleanName(event.target.value) })}
        onKeyDown={(event) => event.key === "Enter" && event.currentTarget.blur()}
      />
    </div>
  );
}
