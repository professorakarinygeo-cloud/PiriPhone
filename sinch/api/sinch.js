const crypto = require('node:crypto');
const { settings } = require('../server.cjs');
function secureEqual(a,b) {
  const digest = value => crypto.createHash('sha256').update(value,'utf8').digest();
  return crypto.timingSafeEqual(digest(a),digest(b));
}
function statusFor(error) {
  const candidates = [error?.statusCode,error?.status,error?.response?.status,error?.response?.statusCode,error?.code];
  const status = candidates.map(Number).find(n=>Number.isInteger(n)&&n>=400&&n<=599);
  return status || null;
}
function diagnostic(stage,error) {
  const status = statusFor(error);
  console.error('PiriPhone: '+stage+(status?' HTTP '+status:' falha de execução'));
  if(status===401||status===403) return stage+': acesso recusado pela Sinch (HTTP '+status+'). Confira se a chave e o projeto pertencem à mesma conta.';
  if(status===404) return stage+': recurso não encontrado (HTTP 404). Confira o projeto, App ID e região.';
  if(status===400) return stage+': solicitação recusada pela Sinch (HTTP 400). Confira a configuração.';
  return stage+': '+(status?'erro HTTP '+status:'falha na consulta')+'.';
}
function createHandler(env = process.env, createClient = config => {
  const { SinchClient } = require('@sinch/sdk-core');
  return new SinchClient({projectId:config.projectId,keyId:config.keyId,
    keySecret:config.keySecret,conversationRegion:config.conversationRegion,logger:{debug(){},info(){},warn(){},error(){}}});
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
    let client;
    try { client=createClient(config); }
    catch (error) { return reply(502,{error:diagnostic('Inicialização',error)}); }
    let numbers=[], moreNumbers=false, testReceived=null, numbersError=null, smsError=null;
    try {
      const page=await client.numbers.list({pageSize:50});
      if(!Array.isArray(page.data)) throw new Error('Página inválida');
      numbers=page.data.filter(n=>typeof n.phoneNumber==='string').map(n=>({
        number:n.phoneNumber,region:n.regionCode||null,expiresAt:n.expireAt||null,
        sms:Array.isArray(n.capability)&&n.capability.includes('SMS')
      }));
      moreNumbers=!!page.hasNextPage;
    } catch(error) { numbersError=diagnostic('Números',error); }
    try {
      const page=await client.conversation.messages.list({
        app_id:config.appId,channel:'SMS',direction:'TO_APP',
        messages_source:'CONVERSATION_SOURCE',page_size:50
      });
      if(!Array.isArray(page.data)) throw new Error('Página inválida');
      // Retorna somente confirmação da mensagem de teste, nunca corpo ou remetente.
      testReceived=page.data.some(m=>m.direction==='TO_APP' &&
        (m.channel_identity?.channel||m.channel)==='SMS' &&
        m.contact_message?.text_message?.text?.trim()==='PiriPhone teste');
    } catch(error) { smsError=diagnostic('Teste de SMS',error); }
    return reply(200,{numbers,moreNumbers,testReceived,numbersError,smsError});
  };
}
module.exports = createHandler();
module.exports.createHandler = createHandler;
