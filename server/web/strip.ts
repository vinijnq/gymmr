export const STRIP = "gymmr.site.aviso";
export const CLOSED = "no-strip";
/** Runs before the first paint, so that a closed strip doesn't show up and then push the page. */
export const hideClosedStrip = `try{localStorage.getItem("${STRIP}")&&document.documentElement.classList.add("${CLOSED}")}catch{}`;
