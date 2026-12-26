import { existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from 'node:fs';
import { randomUUID } from 'node:crypto';
import { dirname } from 'node:path';

const EMPTY = () => ({ users: [], sessions: {}, checks: [], numberReports: [], blocked: [], incidents: [] });

/** Everything Kavach keeps, in one JSON file. Written through a temp file, so a crash cannot leave half of it. */
export class Store {
  constructor(file) {
    this.file = file;
    mkdirSync(dirname(file), { recursive: true });
    this.data = existsSync(file) ? { ...EMPTY(), ...JSON.parse(readFileSync(file, 'utf8')) } : EMPTY();
  }

  save() {
    const temp = `${this.file}.tmp`;
    writeFileSync(temp, JSON.stringify(this.data), { mode: 0o600 });
    renameSync(temp, this.file);
  }

  id() {
    return randomUUID();
  }
}
