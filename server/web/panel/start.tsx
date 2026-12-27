import { createRoot } from "react-dom/client";
import { Door } from "./Door";
import { Panel } from "./Panel";

createRoot(document.getElementById("root")!).render(location.pathname.startsWith("/painel") ? <Panel /> : <Door />);
