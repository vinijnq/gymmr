import type { ReactNode } from "react";
import { qr } from "./qr";

/** Always the newest release, which `.github/workflows/app.yml` publishes with this name. */
const APK = "https://github.com/vinijnq/gymmr/releases/latest/download/gymmr-release.apk";

/** What somebody is on. An iPad says it is a Mac, and no Mac has a screen to touch. */
export const device: "android" | "apple" | "computer" = /android/i.test(navigator.userAgent) ? "android"
  : /iphone|ipad|ipod/i.test(navigator.userAgent) || (/macintosh/i.test(navigator.userAgent) && navigator.maxTouchPoints > 1) ? "apple"
  : "computer";

/** The way to get the app from here, and what to know about it: the file, the same page on the phone, or that there is none. */
export const download: { act: ReactNode; hint: string } = {
  android: {
    act: (
      <a className="button" href={APK} rel="noreferrer">
        Baixar o app
      </a>
    ),
    hint: "Se o celular perguntar, permite a instalação.",
  },
  apple: { act: null, hint: "Ainda não tem para iPhone, só para Android." },
  computer: { act: <Code of={`${location.origin}/app`} />, hint: "Aponta a câmera do teu Android para baixar o app." },
}[device];

function Code({ of }: { of: string }) {
  const rows = qr(of);
  const size = rows.length + 8;
  return (
    <svg className="qr" viewBox={`0 0 ${size} ${size}`} role="img" aria-label={`Código QR para ${of.replace(/^https?:\/\//, "")}`} shapeRendering="crispEdges">
      <path d={`M0 0h${size}v${size}H0z`} fill="#fff" />
      <path d={rows.map((row, y) => row.map((dark, x) => (dark ? `M${x + 4} ${y + 4}h1v1h-1z` : "")).join("")).join("")} fill="#141516" />
    </svg>
  );
}
