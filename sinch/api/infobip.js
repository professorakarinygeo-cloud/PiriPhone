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
    try {
      const url=new URL('/numbers/1/numbers',base);
      url.searchParams.set('limit','50');
      const response=await request(url,{method:'GET',headers:{Authorization:'App '+env.INFOBIP_API_KEY,Accept:'application/json'},redirect:'error',signal:AbortSignal.timeout(10000)});
      if(response.status===401||response.status===403)return reply(502,{error:'A Infobip recusou o acesso. Confira as permissões da chave.'});
      if(response.status===429)return reply(429,{error:'Limite de consultas atingido. Tente novamente mais tarde.'});
      if(!response.ok)return reply(502,{error:'Não foi possível consultar a Infobip (HTTP '+response.status+').'});
      const data=await response.json();
      if(!Array.isArray(data.numbers))return reply(502,{error:'Resposta inesperada da Infobip.'});
      const numbers=data.numbers.flatMap(n=>{
        if(!n||typeof n.number!=='string'||!/^\+?[1-9]\d{5,14}$/.test(n.number))return [];
        return [{number:n.number.startsWith('+')?n.number:'+'+n.number,status:typeof n.status==='string'?n.status:null}];
      });
      return reply(200,{numbers,more:Number(data.numberCount)>data.numbers.length});
    } catch {return reply(502,{error:'Não foi possível consultar a Infobip. Confira a conexão e a conta.'});}
  };
}
module.exports=createHandler();
module.exports.createHandler=createHandler;
