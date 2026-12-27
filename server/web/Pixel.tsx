// All artwork on a 24 × 24 grid, including the small equipment in the sample workout.
const icons = {
  palette: (
    <>
      <path fill="#e07152" d="M6 5h11v2h3v3h2v7h-2v3h-3v2h-5v-2h-2v-4H8v2H4v-2H2v-6h2V7h2z" />
      <path fill="#ffae67" d="M8 2h7v1h3v2h2v3h2v6h-2v3h-2v2h-5v-2h-2v-4H8v2H4v-2H2V9h2V6h2V4h2z" />
      <path fill="#ffda94" d="M8 2h7v1H8v2H6V4h2zM4 6h2v2H4v4H2V9h2z" />
      <path fill="#ff5962" d="M7 6h3v3H7z" />
      <path fill="#a470eb" d="M13 5h3v3h-3z" />
      <path fill="#4ebeff" d="M17 9h3v3h-3z" />
      <path fill="#72ebbc" d="M15 14h3v3h-3z" />
      <path fill="#442640" d="M5 11h2v2H5z" />
    </>
  ),
  dumbbell: (
    <>
      <path className="dumbbell" fill="#9c81fc" d="M3 8h2V5h4v5h6V5h4v3h2v2h2v4h-2v2h-2v3h-4v-5H9v5H5v-3H3v-2H1v-4h2z" />
      <path fill="#ccbcff" d="M5 5h3v2H5zM15 5h3v2h-3zM3 8h1v5H3zm17 0h1v5h-1zM9 10h6v2H9z" />
      <path fill="#7358c0" d="M5 16h4v3H5zm10 0h4v3h-4zM8 7h1v9H8zm10 0h1v9h-1zm-9 6h6v1H9z" />
    </>
  ),
  apple: (
    <>
      <path fill="#68b76c" d="M11 8h2V5h2V3h5v2h-2v2h-4v2h4v1h2v2h1v5h-2v3h-2v2h-4v-1h-2v1H7v-2H5v-3H3v-6h2V9h6z" />
      <path fill="#9fe380" d="M6 8h4v1h4V8h4v2h2v5h-2v3h-2v2h-3v-1h-2v1H8v-2H5v-2H3v-5h1V9h2zM14 4V3h2V2h4v2z" />
      <path fill="#e1ffab" d="M6 10h3v2H7v2H5v-3h1z" />
      <path fill="#f7ae70" d="M9 3h2v2h2v4h-2V6H9z" />
    </>
  ),
  chart: (
    <>
      <path fill="#f9a33f" d="M3 16h4v5H3zm7-4h4v9h-4zm7-5h4v14h-4z" />
      <path fill="#ffda79" d="M3 16h4v2H3zm7-4h4v2h-4zm7-5h4v2h-4zM3 9h3V7h3V5h3V3h3v2h-2v2h-3v2H7v2H3z" />
      <path fill="#d47835" d="M6 18h1v3H6zm7-4h1v7h-1zm7-5h1v12h-1z" />
    </>
  ),
  fire: (
    <>
      <path fill="#ff7549" d="M10 1h2v2h2v2h2v3h2V6h1v4h2v8h-2v2h-2v2H7v-2H5v-2H3v-6h2V9h2v3h1V8h2z" />
      <path fill="#ffb455" d="M12 8h1v3h2v3h2v5h-2v3H9v-2H7v-4h2v-2h2v-3h1z" />
      <path fill="#ffe799" d="M12 14h1v3h2v3h-2v2h-2v-2H9v-2h2v-2h1z" />
    </>
  ),
  bench: (
    <>
      <path fill="#807b9b" d="M3 6h18v2H3zM5 8h2v13H5zm12 9h2v4h-2z" />
      <path fill="#d4ccee" d="M2 4h3v6H2zm17 0h3v6h-3zM7 6h10v1H7z" />
      <path fill="#ed714a" d="M4 14h17v4H4z" />
      <path fill="#ffbd82" d="M4 14h17v2H4z" />
    </>
  ),
};
export function Pixel({ icon }: { icon: keyof typeof icons }) {
  return (
    <svg viewBox="0 0 24 24" className="pixel" aria-hidden="true">
      {icons[icon]}
    </svg>
  );
}

export function Lifter() {
  return (
    <svg className="lifter" viewBox="0 0 110 60" aria-hidden="true">
      <path fill="#180e1e" d="M0 54h11v-2h18v-2h21v-2h16v2h9v2h17v2h18v6H0z" />
      <path fill="#211222" d="M51 6h8v2h1v6h-2v3h5v2h3v6h-4v8h2v17h2v2H55V36h-1v16H44v-2h2V33h2v-8h-4v-6h3v-2h5v-3h-2V8h1z" />
      <path fill="#513044" d="M48 33h5v3h-3v10h-2zM56 34h5v11h-2v-8h-3zM50 18h2v5h6v-5h2v11H50z" />
      <path
        fill="#b15b4a"
        d="M51 11h1v3h2v2h2v-2h2v-3h1v4h-1v3h-6v-3h-1zM46 18h4v4h-3v4h-5v-2h-3v-7h4v4h3zm18 0h-4v4h3v4h5v-2h3v-7h-4v4h-3z"
      />
      <path fill="#ffae64" d="M45 18h4v2h-4zm16 0h4v2h-4zm-22 0h2v5h-2zm30 0h2v5h-2z" />
      <path fill="#302136" d="M22 16h66v2H22zM26 10h4V8h4v17h-4v-2h-4zm50-2h4v2h4v13h-4v2h-4z" />
      <path fill="#79516a" d="M30 9h2v13h-2zm46 0h2v13h-2zM22 16h66v1H22z" />
      <path fill="#ffd59e" d="M30 8h4v1h-4zm46 0h4v1h-4zM39 15h4v3h-4zm28 0h4v3h-4zM51 6h7v1h-7z" />
    </svg>
  );
}
