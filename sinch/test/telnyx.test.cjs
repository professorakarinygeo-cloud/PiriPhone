const assert=require('node:assert/strict');
const test=require('node:test');
const {createHandler}=require('../api/telnyx.js');
const token='test-token-at-least-24-chars';
async function request(overrides={},mock=async()=>({data:[]})){
  let payload,calls=0;
  const handler=createHandler({PIRIPHONE_ACCESS_TOKEN:token,TELNYX_API_KEY:'fake-test-only'},()=>({availablePhoneNumbers:{list:async(q)=>{calls++;return mock(q)}}}));
  const res={setHeader(){},end(body){payload=JSON.parse(body)}};
  await handler({method:'POST',headers:{authorization:'Bearer '+token},body:{country:'US'},...overrides},res);
  return {status:res.statusCode,payload,calls};
}
test('unauthorized requests cannot reach Telnyx',async()=>{let r=await request({headers:{}});assert.equal(r.status,401);assert.equal(r.calls,0)});
test('invalid country rejected',async()=>{let r=await request({body:{country:'123'}});assert.equal(r.status,400);assert.equal(r.calls,0)});
test('real inventory response from mocked SDK',async()=>{let r=await request({},async(q)=>{assert.equal(q.filter.country_code,'US');assert.equal(q.filter.limit,10);return {data:[{phone_number:'+12025550123',features:[{name:'voice'}],cost_information:{currency:'USD',monthly_cost:'1.00',upfront_cost:'0.00'}}]}});assert.equal(r.status,200);assert.equal(r.payload.numbers[0].monthlyCost,'1.00');assert.equal(r.payload.numbers[0].number,'+12025550123')});
test('provider failure is not exposed',async()=>{let r=await request({},async()=>{throw Object.assign(new Error('secret test value'),{status:403})});assert.equal(r.status,502);assert.ok(!JSON.stringify(r.payload).includes('secret test value'))});
