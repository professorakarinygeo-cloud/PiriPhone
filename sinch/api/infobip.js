const {createHash,timingSafeEqual} = require('node:crypto');
const digest = value => createHash('sha256').update(value).digest();
function createHandler(env=process.env, request=fetch) {
  return async (req,res) => {
    res.setHeader('Content-Type','application/json; charset=utf-8');
    res.setHeader('Cache-Control','private, no-store');
    res.setHeader('X-Content-Type-Options','nosniff');
    const reply=(code,body)=>{res.statusCode=code;res.end(JSON.stringify(body));};
    if(req.method!=='POST')return reply(405,{error:'Método não permitido.'});
    if(req.headers['sec-fetch-site']==='cross-site')return reply(403,{error:'Acesso não permitido.'});
    const secret=env.PIRIPHONE_ACCESS_TOKEN||env.PIRIPHONE_ACESS_TOKEN;
    if(!secret||secret.length<24)return reply(503,{error:'Configure a chave privada do PiriPhone.'});
    const auth=req.headers.authorization;
    if(typeof auth!=='string'||auth.length>2048||!auth.startsWith('Bearer ')||!timingSafeEqual(digest(auth.slice(7)),digest(secret)))return reply(401,{error:'Chave privada do PiriPhone inválida.'});
    const base=env.INFOBIP_BASE_URL||'https://3dw1km.api.infobip.com';
    if(!env.INFOBIP_API_KEY||!/^https:\/\/[a-z0-9-]+\.api\.infobip\.com\/?$/i.test(base))return reply(503,{error:'Infobip não configurada no servidor.'});
    let body=req.body||{};
    if(typeof body==='string'){try{body=JSON.parse(body)}catch{return reply(400,{error:'Solicitação inválida.'})}}
    if(!body||typeof body!=='object'||Array.isArray(body))return reply(400,{error:'Solicitação inválida.'});
    const action=body.action||'owned';
    if(!['owned','available','request'].includes(action))return reply(400,{error:'Ação inválida.'});
    if(action!=='owned'&&(typeof body.country!=='string'||!/^[A-Z]{2}$/.test(body.country)))return reply(400,{error:'Informe o país.'});
    const isCatalog=action!=='owned';
    const numberKey=n=>typeof n?.numberKey==='string'&&/^[A-Za-z0-9_-]{1,160}$/.test(n.numberKey)?n.numberKey:null;
    const zero=n=>n?.price&&/^[A-Z]{3}$/.test(n.price.currency||'')&&['setupPrice','initialMonthPrice','pricePerMonth'].every(k=>typeof n.price[k]==='number'&&n.price[k]===0);
    const dedicated=n=>n?.ownership==='DEDICATED'||n?.ownershipType==='DEDICATED';
    if(action==='request'&&(body.confirm!==true||typeof body.number!=='string'||!/^\+[1-9]\d{5,14}$/.test(body.number)))return reply(400,{error:'Confirme a solicitação de um número válido.'});
    if(action==='request'&&env.INFOBIP_ALLOW_NUMBER_REQUESTS!=='true')return reply(403,{error:'A aquisição deve ser habilitada pelo titular da conta.'});
    try {
      const url=new URL(isCatalog?'/numbers/1/numbers/available':'/numbers/1/numbers',base);
      if(isCatalog)url.searchParams.set('country',body.country);
      if(action==='request')url.searchParams.set('number',body.number.slice(1));
      url.searchParams.set('limit','50');
      const response=await request(url,{method:'GET',headers:{Authorization:'App '+env.INFOBIP_API_KEY,Accept:'application/json'},redirect:'error',signal:AbortSignal.timeout(10000)});
      if(response.status===401||response.status===403)return reply(502,{error:'A Infobip recusou o acesso. Confira as permissões da chave.'});
      if(response.status===429)return reply(429,{error:'Limite de consultas atingido. Tente novamente mais tarde.'});
      if(!response.ok)return reply(502,{error:'Não foi possível consultar a Infobip (HTTP '+response.status+').'});
      const data=await response.json();
      if(!Array.isArray(data.numbers))return reply(502,{error:'Resposta inesperada da Infobip.'});
      if(action==='request'){
        const candidate=data.numbers.find(n=>n&&typeof n.number==='string'&&n.number.replace(/^\+/,'')===body.number.slice(1));
        if(!candidate||!dedicated(candidate)||!zero(candidate)||(body.country!=='US'&&!numberKey(candidate)))return reply(409,{error:'Número indisponível, sem preço zero confirmado ou não dedicado. Nenhum pedido enviado.'});
        const order=await request(new URL('/numbers/1/numbers',base),{method:'POST',headers:{Authorization:'App '+env.INFOBIP_API_KEY,Accept:'application/json','Content-Type':'application/json'},body:JSON.stringify(body.country==='US'?{number:candidate.number.replace(/^\+/,'')}:{numberKey:numberKey(candidate)}),redirect:'error',signal:AbortSignal.timeout(10000)});
        if(!order.ok)return reply(502,{error:'Pedido não confirmado. Confira seus números antes de tentar novamente.'});
        const result=await order.json();
        if(typeof result.number!=='string'||result.number.replace(/^\+/,'')!==body.number.slice(1))return reply(502,{error:'Não foi possível confirmar o pedido. Confira seus números.'});
        return reply(200,{numbers:[{number:body.number,status:typeof result.status==='string'?result.status:null}],more:false,requested:true});
      }
      const numbers=data.numbers.flatMap(n=>{
        if(!n||typeof n.number!=='string'||!/^\+?[1-9]\d{5,14}$/.test(n.number))return [];
        const entry={number:n.number.startsWith('+')?n.number:'+'+n.number,status:typeof n.status==='string'?n.status:null};
        if(action==='available'){
          const p=n.price;
          const amount=v=>typeof v==='number'&&Number.isFinite(v)&&v>=0?v:null;
          entry.price={currency:typeof p?.currency==='string'&&/^[A-Z]{3}$/.test(p.currency)?p.currency:null,setup:amount(p?.setupPrice),initialMonth:amount(p?.initialMonthPrice),monthly:amount(p?.pricePerMonth)};
          entry.capabilities=Array.isArray(n.capabilities)?n.capabilities.filter(c=>typeof c==='string'):[];
          entry.requestable=env.INFOBIP_ALLOW_NUMBER_REQUESTS==='true'&&dedicated(n)&&zero(n)&&(body.country==='US'||!!numberKey(n));
        }
        return [entry];
      });
      return reply(200,{numbers,more:Number(data.numberCount)>data.numbers.length});
    } catch {return reply(502,{error:action==='request'?'Pedido não confirmado. Confira seus números antes de tentar novamente.':'Não foi possível consultar a Infobip. Confira a conexão e a conta.'});}
  };
}
module.exports=createHandler();
module.exports.createHandler=createHandler;
