import { hydrateRoot } from "react-dom/client";
import { App } from "./App";
import { pages, type Page } from "./pages";

const path = location.pathname.replace(/\//g, "");
hydrateRoot(document.getElementById("root")!, <App page={path in pages ? (path as Page) : "index"} />);
