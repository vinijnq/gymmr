// The same list the admin sees on the site, from the container's terminal.
import { Database } from "bun:sqlite";

const db = new Database(process.env.DATA_FILE || "data/gymmr.db", { readonly: true });
console.table(db.query("SELECT created, audience, name, gym, email FROM contact ORDER BY created DESC").all());
db.close();
