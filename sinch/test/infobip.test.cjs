const {test}=require('node:test');
const assert=require('node:assert/strict');
const {createHandler}=require('../api/infobip.js');
const env={PIRIPHONE_ACCESS_TOKEN:'x'.repeat(32),INFOBIP_API_KEY:'mock-key',INFOBIP_BASE_URL:'https://mock.api.infobip.com'};
async function invoke(handler,headers={},method='POST'){
  const res={setHeader(){},end(body){this.body=JSON.parse(body)}};
  await handler({method,headers},res);return res;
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
