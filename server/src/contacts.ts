// Only accessible from the container's terminal. Never serve the contact list over HTTP.
import { Database } from "bun:sqlite";

const db = new Database(process.env.DATA_FILE || "data/gymmr.db", { readonly: true });
console.table(db.query("SELECT created, audience, name, gym, email FROM contact ORDER BY created DESC").all());
db.close();
