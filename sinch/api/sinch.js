const crypto = require('node:crypto');
const { settings, snapshot } = require('../server.cjs');
function secureEqual(a,b) {
  const digest = value => crypto.createHash('sha256').update(value,'utf8').digest();
  return crypto.timingSafeEqual(digest(a),digest(b));
}
function createHandler(env = process.env, createClient = config => {
  const { SinchClient } = require('@sinch/sdk-core');
  return new SinchClient({projectId:config.projectId,keyId:config.keyId,
    keySecret:config.keySecret,conversationRegion:config.conversationRegion});
}) {
  return async function handler(req,res) {
    res.setHeader('Cache-Control','private, no-store, max-age=0');
    res.setHeader('X-Content-Type-Options','nosniff');
    res.setHeader('X-Frame-Options','DENY');
    res.setHeader('Referrer-Policy','no-referrer');
    res.setHeader('Content-Type','application/json; charset=utf-8');
    function reply(code,data) {
      res.statusCode=code;
      res.end(JSON.stringify(data));
    }
    if (req.method !== 'POST') return reply(405,{error:'Método não permitido.'});
    if (req.headers['sec-fetch-site'] === 'cross-site') return reply(403,{error:'Acesso não permitido.'});
    // Aceita também o nome cadastrado originalmente no painel Vercel.
    const secret=env.PIRIPHONE_ACCESS_TOKEN || env.PIRIPHONE_ACESS_TOKEN;
    if (typeof secret !== 'string' || secret.length < 24) {
      return reply(503,{error:'Painel bloqueado. Configure a chave privada no servidor.'});
    }
    const header=req.headers.authorization || '';
    if (typeof header !== 'string' || header.length > 2048 || !header.startsWith('Bearer ') || !secureEqual(header.slice(7),secret)) {
      return reply(401,{error:'Chave de acesso inválida.'});
    }
    let config;
    try { config=settings(env); }
    catch { return reply(503,{error:'Configure as credenciais Sinch no servidor.'}); }
    try {
      const client=createClient(config);
      const data=await snapshot(client,config.appId);
      // A publicação online verifica apenas uma mensagem de teste declarada.
      // Nenhum outro texto ou código recebido é retornado pelo painel.
      const testReceived = data.messages.some(m => m.text.trim() === 'PiriPhone teste');
      return reply(200,{numbers:data.numbers,moreNumbers:data.moreNumbers,testReceived});
    } catch {
      console.error('PiriPhone: falha na consulta autorizada à Sinch.');
      return reply(502,{error:'Não foi possível consultar a Sinch. Revise as permissões, a região e o aplicativo SMS.'});
    }
  };
}
module.exports = createHandler();
module.exports.createHandler = createHandler;
