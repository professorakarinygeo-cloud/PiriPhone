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
// Fixed, inbound-only greeting. It never listens to, records, or forwards caller audio.
const greeting = {commands:[
  {command:'answer'},
  {command:'messages',messages:[{type:'SAY',say:{text:'Olá! Você ligou para o PiriPhone. O atendimento de voz está funcionando. Até logo!',voiceName:'Thalita'}}],
    events:{onFinish:[{command:'hangup'}]}}
]};
const uuid = value => typeof value==='string' && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
const voiceId = n => n?.voiceConfiguration?.type==='RTC' && !n.voiceConfiguration.scheduledVoiceProvisioning
  ? (n.voiceConfiguration.appId || n.voiceConfiguration.serviceId || null) : null;
async function voiceRequest(config, method, suffix, body, transport=fetch) {
  const url='https://voice.api.sinch.com/v2/projects/'+encodeURIComponent(config.projectId)+suffix;
  const result=await transport(url,{method,redirect:'error',signal:AbortSignal.timeout(8000),
    headers:{Authorization:'Basic '+Buffer.from(config.keyId+':'+config.keySecret).toString('base64'),
      Accept:'application/json','Content-Type':'application/json'},
    ...(body ? {body:JSON.stringify(body)} : {})});
  if(!result.ok) throw Object.assign(new Error('Voice API'),{status:result.status});
  return result.json();
}
async function activateVoice(client, config, phone, transport=fetch) {
  if(typeof phone!=='string' || !/^\+[1-9][0-9]{6,14}$/.test(phone)) return {status:400,error:'Número inválido.'};
  const page=await client.numbers.list({pageSize:50});
  if(!Array.isArray(page.data)||page.hasNextPage) return {status:409,error:'Não foi possível confirmar que o serviço é exclusivo deste número. Configure a voz pela Sinch.'};
  const number=page.data.find(n=>n.phoneNumber===phone);
  const id=voiceId(number);
  if(!number?.capability?.includes('VOICE') || !uuid(id)) return {status:409,error:'Associe primeiro o número a um serviço Programmable Voice no painel Sinch.'};
  if(page.data.filter(n=>voiceId(n)===id).length!==1) return {status:409,error:'O serviço atende outros números. Não alterei a configuração existente.'};
  const path='/services/'+encodeURIComponent(id);
  const service=await voiceRequest(config,'GET',path,undefined,transport);
  if(service.serviceId!==id) return {status:409,error:'Não foi possível confirmar o serviço de voz.'};
  if(service.callBehavior?.type!=='NONE') return {status:409,error:'Este serviço já tem uma configuração de voz ou não está disponível para alteração automática. Confira no painel Sinch; nada foi alterado.'};
  const check=await voiceRequest(config,'POST','/svaml/validate',{svaml:greeting},transport);
  if(check.isValid!==true) return {status:409,error:'Sinch não validou a saudação de teste. Nada foi alterado.'};
  const updated=await voiceRequest(config,'PATCH',path,{callBehavior:{type:'STATIC',static:greeting}},transport);
  if(updated.serviceId!==id || updated.callBehavior?.type!=='STATIC') return {status:502,error:'A Sinch não confirmou a configuração. Confira o serviço no painel antes de tentar novamente.'};
  return {status:200,configured:true};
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
    let body=req.body;
    if(typeof body==='string'){ try{body=JSON.parse(body)}catch{return reply(400,{error:'Solicitação inválida.'})} }
    if(body?.action==='activateVoice'){
      try {
        const result=await activateVoice(client,config,body.number);
        const {status,...data}=result;
        return reply(status,data);
      } catch(error) { return reply(502,{error:diagnostic('Atendimento de voz',error)+' Confira se o número está associado a um serviço Voice API v2.'}); }
    }
    let numbers=[], moreNumbers=false, testReceived=null, numbersError=null, smsError=null;
    try {
      const page=await client.numbers.list({pageSize:50});
      if(!Array.isArray(page.data)) throw new Error('Página inválida');
      numbers=page.data.filter(n=>typeof n.phoneNumber==='string').map(n=>({
        number:n.phoneNumber,region:n.regionCode||null,expiresAt:n.expireAt||null,
        sms:Array.isArray(n.capability)&&n.capability.includes('SMS'),
        voice:Array.isArray(n.capability)&&n.capability.includes('VOICE'),
        voiceAssigned:!!voiceId(n)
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

module.exports.activateVoice = activateVoice;
