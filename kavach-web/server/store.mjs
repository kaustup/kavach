import { existsSync, mkdirSync, readFileSync, renameSync, statSync, writeFileSync } from 'node:fs';
import { randomUUID } from 'node:crypto';
import { dirname } from 'node:path';

const FULL_AT = 50_000_000;

const EMPTY = () => ({ users: [], sessions: {}, checks: [], numberReports: [], blocked: [], incidents: [] });

/** Everything Kavach keeps, in one JSON file. Written through a temp file, so a crash cannot leave half of it. */
export class Store {
  constructor(file) {
    this.file = file;
    mkdirSync(dirname(file), { recursive: true });
    this.size = existsSync(file) ? statSync(file).size : 0;
    this.data = existsSync(file) ? { ...EMPTY(), ...JSON.parse(readFileSync(file, 'utf8')) } : EMPTY();
  }

  save() {
    const temp = `${this.file}.tmp`;
    const text = JSON.stringify(this.data);
    writeFileSync(temp, text, { mode: 0o600 });
    renameSync(temp, this.file);
    this.size = Buffer.byteLength(text);
  }

  /** Nothing new is taken in from here on, so that visitors cannot fill the disk. */
  get full() {
    return this.size > FULL_AT;
  }

  id() {
    return randomUUID();
  }
}
