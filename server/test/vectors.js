// Writes the examples both the app and the server's tests must agree on: node test/vectors.js
import { writeFileSync } from 'node:fs';
import { keyOf, seal, tokenOf } from './phone.js';
const s = { id: 'abcd2345', secret: 'k7mnpq2rstuvwxyz' };
const plain = '{"name":"आरोही","amount":1500}';
writeFileSync(new URL('vectors.json', import.meta.url), JSON.stringify({ ...s, token: tokenOf(s), key: keyOf(s), plain, sealed: seal(s, 'claim', plain, Buffer.alloc(12, 7)) }, null, 2) + '\n');
