/** The script that says where they go on to. It is in the head of every page, see `src/panel.ts`. */
export const WAY = "/painel/api/way";

/** What the button says, for each place that somebody who is signed in may have to go on to. */
const ways = { painel: "Meu painel", cadastro: "Terminar cadastro", plano: "Escolher plano" };

/**
 * A link for whoever is not signed in, and in its place the way on for whoever is. The page is the same file for
 * everybody, so it has all of them, and `site.css` shows the one that `/painel/api/way` said before the first paint.
 */
export function Way({ className, href, children }: { className: string; href: string; children: string }) {
  return (
    <>
      <a className={className} href={href} data-way="">
        {children}
      </a>
      {Object.entries(ways).map(([way, words]) => (
        <a key={way} className={className} href={"/" + way} data-way={way}>
          {words}
        </a>
      ))}
    </>
  );
}

/**
 * A page that the browser kept for its back button is from before they signed in or left. It is put away with those
 * links hidden, asks again when it comes back, and only then shows them, so nobody sees the wrong one first.
 */
export function watchBack() {
  const root = document.documentElement;
  addEventListener("pagehide", ({ persisted }: PageTransitionEvent) => persisted && root.classList.add("asking"));
  addEventListener("pageshow", ({ persisted }: PageTransitionEvent) => {
    if (!persisted) return;
    const script = document.createElement("script");
    const done = () => {
      root.classList.remove("asking");
      script.remove();
    };
    script.src = `${WAY}?${Date.now()}`;
    script.onload = script.onerror = done;
    document.head.append(script);
    // With no internet, what it said before is better than nothing.
    setTimeout(done, 3_000);
  });
}
