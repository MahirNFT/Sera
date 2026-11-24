import sharp from 'sharp';
import { readFile } from 'node:fs/promises';
const source = await readFile(new URL('../public/sera-signature-symbol.svg', import.meta.url));
await sharp(source).resize(200, 220, { fit: 'contain', background: '#ffffff' }).flatten({ background: '#ffffff' }).png().toFile(new URL('../public/sera-signature-email.png', import.meta.url).pathname);
