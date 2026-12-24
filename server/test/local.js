// The server with a pretend Razorpay and a pretend Firebase, left running for the app's tests and for trying things by hand.
//   PORT           where the server listens (8787)
//   RAZORPAY_PORT  the pretend payment pages (8788)
//   CONTROL_PORT   GET /tick runs the five-minute timer now, as if an hour had passed (8789)
import { createServer } from 'node:http';
import { firebase, razorpay, start } from './world.js';

process.env.RAZORPAY_PORT ??= '8788';
const rzp = await razorpay();
const w = await start({ rzp, fcm: await firebase(), port: Number(process.env.PORT ?? 8787) });
createServer(async (req, res) => {
  if (req.url === '/tick') await w.tick(Date.now() + 3_600_000);
  if (req.url === '/away') rzp.away = true;
  if (req.url === '/back') rzp.away = false;
  res.end('ok\n');
}).listen(Number(process.env.CONTROL_PORT ?? 8789), '127.0.0.1');
console.log(`Server on ${w.url}, payment pages on ${rzp.url}`);
