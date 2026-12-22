const {test}=require('node:test');
const assert=require('node:assert/strict');
const {createHandler}=require('../api/infobip.js');
const env={PIRIPHONE_ACCESS_TOKEN:'x'.repeat(32),INFOBIP_API_KEY:'mock-key',INFOBIP_BASE_URL:'https://mock.api.infobip.com'};
async function invoke(handler,headers={},method='POST',body){
  const res={setHeader(){},end(body){this.body=JSON.parse(body)}};
  await handler({method,headers,body},res);return res;
}
test('blocks unauthorized requests without contacting Infobip',async()=>{
  const h=createHandler(env,()=>{throw new Error('must not call')});
  assert.equal((await invoke(h)).statusCode,401);
  assert.equal((await invoke(h,{},'GET')).statusCode,405);
  assert.equal((await invoke(h,{'sec-fetch-site':'cross-site'})).statusCode,403);
});
test('lists assigned numbers using only GET, never returns secret',async()=>{
  const h=createHandler(env,async(url,options)=>{
    assert.equal(url.hostname,'mock.api.infobip.com');
    assert.equal(url.pathname,'/numbers/1/numbers');
    assert.equal(options.method,'GET');
    assert.equal(options.headers.Authorization,'App mock-key');
    return {ok:true,status:200,json:async()=>({numbers:[{number:'5511999999999',status:'ACTIVE',secret:'hidden'}],numberCount:1})};
  });
  const res=await invoke(h,{authorization:'Bearer '+env.PIRIPHONE_ACCESS_TOKEN});
  assert.equal(res.statusCode,200);
  assert.deepEqual(res.body,{numbers:[{number:'+5511999999999',status:'ACTIVE'}],more:false});
});
test('does not expose upstream errors or use bad host',async()=>{
  const headers={authorization:'Bearer '+env.PIRIPHONE_ACCESS_TOKEN};
  assert.equal((await invoke(createHandler({...env,INFOBIP_BASE_URL:'https://example.org'},()=>{throw Error('must not call')}),headers)).statusCode,503);
  assert.equal((await invoke(createHandler(env,async()=>({status:403,ok:false})),headers)).statusCode,502);
});

test('catalog uses country filter and returns quoted prices without ordering',async()=>{
 const headers={authorization:'Bearer '+env.PIRIPHONE_ACCESS_TOKEN};
 const h=createHandler(env,async(url,options)=>{
   assert.equal(url.pathname,'/numbers/1/numbers/available');assert.equal(url.searchParams.get('country'),'BR');assert.equal(options.method,'GET');
   return {ok:true,status:200,json:async()=>({numbers:[{number:'5511999999999',ownership:'DEDICATED',price:{currency:'USD',setupPrice:0,pricePerMonth:0,initialMonthPrice:0}}],numberCount:1})};
 });
 const r=await invoke(h,headers,'POST',{action:'available',country:'BR'});
 assert.equal(r.statusCode,200);assert.equal(r.body.numbers[0].price.monthly,0);assert.equal(r.body.numbers[0].requestable,false);
});
test('requests are blocked unless account owner enables them',async()=>{
 const r=await invoke(createHandler(env,()=>{throw Error('must not call')}),{authorization:'Bearer '+env.PIRIPHONE_ACCESS_TOKEN},'POST',{action:'request',country:'BR',number:'+5511999999999',confirm:true});
 assert.equal(r.statusCode,403);
});
test('rejects nonzero price before sending a request',async()=>{
 const allowed={...env,INFOBIP_ALLOW_NUMBER_REQUESTS:'true'};
 const h=createHandler(allowed,async(url,options)=>{
   assert.equal(options.method,'GET');return {ok:true,status:200,json:async()=>({numbers:[{number:'5511999999999',numberKey:'test',ownership:'DEDICATED',price:{currency:'USD',setupPrice:0,pricePerMonth:1,initialMonthPrice:0}}]})};
 });
 const r=await invoke(h,{authorization:'Bearer '+env.PIRIPHONE_ACCESS_TOKEN},'POST',{action:'request',country:'BR',number:'+5511999999999',confirm:true});
 assert.equal(r.statusCode,409);
});
test('mocked confirmed zero quote makes one provider request',async()=>{
 const allowed={...env,INFOBIP_ALLOW_NUMBER_REQUESTS:'true'};let calls=0;
 const h=createHandler(allowed,async(url,options)=>{
   calls++;
   if(calls===1)return {ok:true,status:200,json:async()=>({numbers:[{number:'5511999999999',numberKey:'mock-id',ownership:'DEDICATED',price:{currency:'USD',setupPrice:0,pricePerMonth:0,initialMonthPrice:0}}]})};
   assert.equal(options.method,'POST');assert.deepEqual(JSON.parse(options.body),{numberKey:'mock-id'});
   return {ok:true,status:200,json:async()=>({number:'5511999999999',status:'ACTIVE'})};
 });
 const r=await invoke(h,{authorization:'Bearer '+env.PIRIPHONE_ACCESS_TOKEN},'POST',{action:'request',country:'BR',number:'+5511999999999',confirm:true});
 assert.equal(r.statusCode,200);assert.equal(r.body.requested,true);assert.equal(calls,2);
});
