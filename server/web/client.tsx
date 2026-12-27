import { hydrateRoot } from "react-dom/client";
import { App } from "./App";

const page = location.pathname === "/guia" ? "guia" : location.pathname === "/alunos" ? "alunos" : "index";
hydrateRoot(document.getElementById("root")!, <App page={page} />);
