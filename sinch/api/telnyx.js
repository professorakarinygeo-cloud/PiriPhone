const crypto = require('node:crypto');
const clients = env => {
  const { Telnyx } = require('telnyx');
  return new Telnyx({apiKey:env.TELNYX_API_KEY,timeout:10000,maxRetries:0});
};
function equal(a,b) {
  const hash = s => crypto.createHash('sha256').update(s).digest();
  return crypto.timingSafeEqual(hash(a),hash(b));
}
function createHandler(env=process.env,createClient=clients) {
  return async function handler(req,res) {
    res.setHeader('Cache-Control','private, no-store');
    res.setHeader('Content-Type','application/json; charset=utf-8');
    res.setHeader('X-Content-Type-Options','nosniff');
    const reply=(status,body)=>{res.statusCode=status;res.end(JSON.stringify(body));};
    if(req.method!=='POST') return reply(405,{error:'Método não permitido.'});
    if(req.headers['sec-fetch-site']==='cross-site') return reply(403,{error:'Acesso não permitido.'});
    const secret=env.PIRIPHONE_ACCESS_TOKEN||env.PIRIPHONE_ACESS_TOKEN;
    if(typeof secret!=='string'||secret.length<24) return reply(503,{error:'Configure a chave privada do PiriPhone.'});
    const authorization=req.headers.authorization||'';
    if(typeof authorization!=='string'||authorization.length>2048||!authorization.startsWith('Bearer ')||!equal(authorization.slice(7),secret)) return reply(401,{error:'Chave privada do PiriPhone inválida.'});
    if(!env.TELNYX_API_KEY) return reply(503,{error:'Telnyx não configurada no servidor.'});
    let body=req.body;
    if(typeof body==='string'){try{body=JSON.parse(body)}catch{return reply(400,{error:'Solicitação inválida.'})}}
    const country=body?.country;
    if(typeof country!=='string'||!/^[A-Z]{2}$/.test(country)) return reply(400,{error:'Informe um país válido.'});
    try {
      const client=createClient(env);
      const result=await client.availablePhoneNumbers.list({filter:{country_code:country,limit:10}});
      if(!Array.isArray(result.data)) throw new Error('Resposta inválida');
      const numbers=result.data.filter(n=>typeof n.phone_number==='string'&&/^\+[1-9][0-9]{6,14}$/.test(n.phone_number)).map(n=>({
        number:n.phone_number,
        features:Array.isArray(n.features)?n.features.map(f=>f?.name).filter(x=>typeof x==='string'):[],
        currency:n.cost_information?.currency||null,
        monthlyCost:n.cost_information?.monthly_cost??null,
        upfrontCost:n.cost_information?.upfront_cost??null
      }));
      return reply(200,{numbers,country});
    } catch(error) {
      const status=Number(error?.status);
      console.error('Telnyx: consulta falhou',Number.isInteger(status)?status:'sem status');
      if(status===401||status===403)return reply(502,{error:'Telnyx recusou o acesso. Confira a chave e a verificação da conta.'});
      if(status===429)return reply(429,{error:'Limite de consultas atingido. Tente mais tarde.'});
      if(status===400||status===422)return reply(422,{error:'A Telnyx recusou a consulta desse país. Confira a disponibilidade da sua conta.'});
      return reply(502,{error:'Não foi possível consultar a Telnyx agora.'});
    }
  };
}
module.exports=createHandler();
module.exports.createHandler=createHandler;
