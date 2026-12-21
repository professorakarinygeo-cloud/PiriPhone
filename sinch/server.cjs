const http = require('node:http');
const { readFileSync } = require('node:fs');
const path = require('node:path');

const required = ['SINCH_PROJECT_ID','SINCH_KEY_ID','SINCH_KEY_SECRET','SINCH_APP_ID','SINCH_REGION'];
function settings(env = process.env) {
  const missing = required.filter(key => !env[key]?.trim());
  if (missing.length) throw new Error('Defina: ' + missing.join(', '));
  if (!['us','eu','br'].includes(env.SINCH_REGION)) throw new Error('SINCH_REGION deve ser us, eu ou br.');
  const port = Number(env.PORT || 8787);
  if (!Number.isInteger(port) || port < 1024 || port > 65535) throw new Error('PORT inválida.');
  return { projectId: env.SINCH_PROJECT_ID, keyId: env.SINCH_KEY_ID, keySecret: env.SINCH_KEY_SECRET,
    conversationRegion: env.SINCH_REGION, appId: env.SINCH_APP_ID, port };
}

async function snapshot(sinch, appId) {
  // Apenas consultas: nenhuma chamada de aluguel, envio ou liberação.
  const numbersPage = await sinch.numbers.list({ capability: 'SMS', pageSize: 50 });
  const numbers = numbersPage.data.filter(n => typeof n.phoneNumber === 'string' &&
    n.capability?.includes('SMS')).map(n => ({
    number: n.phoneNumber, region: n.regionCode || null, expiresAt: n.expireAt || null
  }));
  const messagePage = await sinch.conversation.messages.list({
    app_id: appId, channel: 'SMS', direction: 'TO_APP',
    messages_source: 'CONVERSATION_SOURCE', page_size: 50
  });
  const messages = messagePage.data.filter(m => m.direction === 'TO_APP' &&
    (m.channel_identity?.channel || m.channel) === 'SMS' &&
    typeof m.contact_message?.text_message?.text === 'string').map(m => ({
    id: m.id, from: m.channel_identity?.identity || 'Remetente não informado',
    text: m.contact_message.text_message.text, receivedAt: m.accept_time || null
  }));
  return { numbers, messages, moreNumbers: !!numbersPage.hasNextPage, moreMessages: !!messagePage.hasNextPage };
}

function makeServer(sinch, config) {
  const page = readFileSync(path.join(__dirname, 'panel.html'));
  const expectedHost = '127.0.0.1:' + config.port;
  let pending = null, last = null, lastAt = 0;
  return http.createServer(async (req, res) => {
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('X-Frame-Options', 'DENY');
    res.setHeader('Referrer-Policy', 'no-referrer');
    res.setHeader('Content-Security-Policy', "default-src 'self'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");
    // Painel exclusivamente local. Sem CORS, sem publicação de SMS.
    if (req.headers.host !== expectedHost || req.headers['sec-fetch-site'] === 'cross-site') {
      res.writeHead(403).end('Acesso local somente.'); return;
    }
    if (req.method !== 'GET') { res.writeHead(405).end(); return; }
    if (req.url === '/') { res.writeHead(200, {'Content-Type':'text/html; charset=utf-8'}).end(page); return; }
    if (req.url !== '/api/sinch') { res.writeHead(404).end(); return; }
    try {
      if (!last || Date.now() - lastAt > 15000) {
        if (!pending) pending = snapshot(sinch, config.appId).then(data => {
          last = data; lastAt = Date.now(); return data;
        }).finally(() => { pending = null; });
        await pending;
      }
      res.writeHead(200, {'Content-Type':'application/json; charset=utf-8'}).end(JSON.stringify(last));
    } catch {
      res.writeHead(502, {'Content-Type':'application/json; charset=utf-8'}).end(JSON.stringify({
        error: 'Não foi possível consultar a Sinch. Confira as credenciais, a região, as permissões e o aplicativo SMS.'
      }));
    }
  });
}

if (require.main === module) {
  try {
    const config = settings();
    const { SinchClient } = require('@sinch/sdk-core');
    const client = new SinchClient({projectId:config.projectId,keyId:config.keyId,
      keySecret:config.keySecret,conversationRegion:config.conversationRegion});
    makeServer(client, config).listen(config.port, '127.0.0.1', () => {
      console.log('PiriPhone privado: http://127.0.0.1:' + config.port);
    });
  } catch (err) {
    console.error(err instanceof Error && /^(Defina:|SINCH_REGION|PORT)/.test(err.message)
      ? err.message : 'Não foi possível iniciar o painel. Confira a instalação.');
    process.exitCode = 1;
  }
}
module.exports = { settings, snapshot, makeServer };
