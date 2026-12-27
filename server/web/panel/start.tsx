import { createRoot } from "react-dom/client";
import { Enter } from "./Enter";
import { Panel } from "./Panel";

createRoot(document.getElementById("root")!).render(location.pathname.startsWith("/entrar") ? <Enter /> : <Panel />);
