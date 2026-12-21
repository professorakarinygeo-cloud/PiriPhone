const crypto = require('node:crypto');
const clients = env => {
  const { Telnyx } = require('telnyx');
  return new Telnyx({apiKey:env.TELNYX_API_KEY,timeout:10000,maxRetries:0});
};
function equal(a,b) {
  const hash = s => crypto.createHash('sha256').update(s).digest();
  return crypto.timingSafeEqual(hash(a),hash(b));
}
function prices(n) {
  return {currency:n?.cost_information?.currency||null,monthlyCost:n?.cost_information?.monthly_cost??null,upfrontCost:n?.cost_information?.upfront_cost??null};
}
const validNumber=n=>typeof n==='string'&&/^\+[1-9][0-9]{6,14}$/.test(n);
const validCost=n=>typeof n==='string'&&/^\d{1,8}(\.\d{1,6})?$/.test(n);
const completePrice=p=>typeof p?.currency==='string'&&/^[A-Z]{3}$/.test(p.currency)&&validCost(p.monthlyCost)&&validCost(p.upfrontCost);
const samePrice=(a,b)=>completePrice(a)&&completePrice(b)&&a.currency===b.currency&&Number(a.monthlyCost)===Number(b.monthlyCost)&&Number(a.upfrontCost)===Number(b.upfrontCost);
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
    const action=body?.action||'search';
    if(!['search','activate'].includes(action))return reply(400,{error:'Ação inválida.'});
    let sendingOrder=false;
    try {
      const client=createClient(env);
      if(action==='activate'){
        if(body.confirm!==true||!validNumber(body.number)||!completePrice(body.price))return reply(400,{error:'Confirme o número e os valores antes de ativar.'});
        const checked=await client.availablePhoneNumbers.list({filter:{country_code:country,phone_number:{contains:body.number.slice(1)},limit:10}});
        const actual=checked.data?.find(n=>n.phone_number===body.number);
        if(!actual)return reply(409,{error:'Número indisponível. Faça uma nova busca.'});
        if(!samePrice(prices(actual),body.price))return reply(409,{error:'Preço alterado ou indisponível. Faça uma nova busca para revisar os valores.'});
        sendingOrder=true;
        const order=(await client.numberOrders.create({phone_numbers:[{phone_number:body.number}]})).data;
        if(!order?.id||!order.phone_numbers?.some(n=>n.phone_number===body.number)){
          return reply(502,{error:'Não foi possível confirmar o pedido. Confira sua conta Telnyx antes de tentar novamente.'});
        }
        return reply(200,{orderId:order.id,status:order.status||'unknown',number:body.number,requirementsMet:order.requirements_met??null});
      }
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
      console.error('Telnyx: operação falhou',Number.isInteger(status)?status:'sem status');
      if(sendingOrder)return reply(502,{error:'Não foi possível confirmar a ativação'+(Number.isInteger(status)?' (HTTP '+status+')':'')+'. Confira os pedidos na sua conta Telnyx antes de tentar novamente.'});
      if(status===401||status===403)return reply(502,{error:'Telnyx recusou o acesso. Confira a chave e a verificação da conta.'});
      if(status===429)return reply(429,{error:'Limite de consultas atingido. Tente mais tarde.'});
      if(status===400||status===422)return reply(422,{error:'A Telnyx recusou a consulta desse país. Confira a disponibilidade da sua conta.'});
      return reply(502,{error:'Não foi possível consultar a Telnyx agora.'});
    }
  };
}
module.exports=createHandler();
module.exports.createHandler=createHandler;
