// Test en jeu avec deux bots (Alpha, Bravo) sur le serveur de test.
// Verifie : un non-membre ne peut pas casser dans un chunk de faction, un membre si.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');

const HOST = '127.0.0.1', PORT = 25565, VERSION = '1.21.1';
const sleep = ms => new Promise(r => setTimeout(r, ms));
const results = [];
let failed = false;
function check(name, ok, detail = '') {
  results.push(`${ok ? 'OK  ' : 'FAIL'} ${name}${detail ? ' (' + detail + ')' : ''}`);
  if (!ok) failed = true;
  console.log(results[results.length - 1]);
}

function join(username) {
  return new Promise((resolve, reject) => {
    const bot = mineflayer.createBot({ host: HOST, port: PORT, username, version: VERSION, auth: 'offline' });
    const chat = [];
    bot.on('messagestr', m => { chat.push(m); console.log(`[${username}] ${m}`); });
    bot.once('spawn', () => resolve({ bot, chat }));
    bot.once('kicked', r => reject(new Error(username + ' kicked: ' + JSON.stringify(r))));
    bot.once('error', reject);
  });
}

async function cmd(b, c, wait = 1500) { b.bot.chat(c); await sleep(wait); }

// Le client predit la casse localement : on juge sur le refus d'OPAC dans le chat
// (bloque) et, sinon, sur l'etat du bloc apres resynchronisation (casse).
async function tryBreak(b, pos) {
  const block = b.bot.blockAt(pos);
  if (!block || block.name === 'air') return 'deja vide';
  const before = b.chat.length;
  try {
    await Promise.race([b.bot.dig(block, true), sleep(4000)]);
  } catch (e) { /* refuse cote serveur */ }
  try { b.bot.stopDigging(); } catch (e) { }
  await sleep(1500);
  const denied = b.chat.slice(before).some(m => m.includes('not allowed to interact'));
  if (denied) return 'present';
  const after = b.bot.blockAt(pos);
  return after && after.name !== 'air' ? 'present' : 'casse';
}

(async () => {
  const A = await join('Alpha');
  await sleep(2000);
  const B = await join('Bravo');
  await sleep(2000);

  // Alpha est op (ops.json) : il place les deux bots au centre du chunk 0,0 puis se retire l'op.
  await cmd(A, '/gamemode survival Alpha');
  await cmd(A, '/gamemode survival Bravo');
  await cmd(A, '/tp Alpha 8 -60 8');
  await cmd(A, '/tp Bravo 9 -60 9');
  await cmd(A, '/deop Alpha', 2000);

  const y = -61;
  const p1 = new Vec3(6, y, 8), p2 = new Vec3(10, y, 8), p3 = new Vec3(8, y, 6), p4 = new Vec3(8, y, 11), p5 = new Vec3(11, y, 10);

  await cmd(A, '/faction creer Test');
  check('creation de la faction', A.chat.some(m => m.includes('Faction Test creee')));
  await cmd(A, '/faction claim');
  check('claim au nom de la faction', A.chat.some(m => m.includes('chunk claime pour Test')));

  check('non-membre bloque', (await tryBreak(B, p1)) === 'present');
  check('membre (chef) peut casser', (await tryBreak(A, p2)) === 'casse');

  await cmd(A, '/faction inviter Bravo');
  check('invitation recue', B.chat.some(m => m.includes("t'invite dans la faction Test")));
  await cmd(B, '/faction rejoindre Test');
  check('Bravo a rejoint', B.chat.some(m => m.includes('Tu as rejoint Test')));
  check('nouveau membre peut casser', (await tryBreak(B, p3)) === 'casse');

  await cmd(A, '/faction forceload');
  check('forceload', A.chat.some(m => m.includes('reste charge en permanence')));
  await cmd(A, '/faction creer Deux');
  await cmd(A, '/faction claim', 1500);
  check('plusieurs factions : nom demande', A.chat.some(m => m.includes('plusieurs factions')));
  await cmd(A, '/faction info Test');
  check('info', A.chat.some(m => m.includes('Membres : Alpha (chef), Bravo')));

  await cmd(A, '/faction exclure Bravo Test');
  check('exclusion', B.chat.some(m => m.includes('Tu as ete exclu de Test')));
  check('exclu de nouveau bloque', (await tryBreak(B, p4)) === 'present');

  await cmd(A, '/faction dissoudre Test confirmer');
  check('dissolution', A.chat.some(m => m.includes('Test est dissoute')));
  check('apres dissolution, chunk libre', (await tryBreak(B, p5)) === 'casse');

  console.log('\n===== RESULTATS =====\n' + results.join('\n'));
  A.bot.quit(); B.bot.quit();
  await sleep(1000);
  process.exit(failed ? 1 : 0);
})().catch(e => { console.error(e); process.exit(2); });
