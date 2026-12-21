const assert=require('node:assert/strict');
const test=require('node:test');
const {createHandler}=require('../api/telnyx.js');
const token='test-token-at-least-24-chars';
async function request(overrides={},mock=async()=>({data:[]}),order=async()=>({data:{}})){
  let payload,calls=0,orders=0;
  const handler=createHandler({PIRIPHONE_ACCESS_TOKEN:token,TELNYX_API_KEY:'fake-test-only'},()=>({availablePhoneNumbers:{list:async(q)=>{calls++;return mock(q)}},numberOrders:{create:async(q)=>{orders++;return order(q)}}}));
  const res={setHeader(){},end(body){payload=JSON.parse(body)}};
  await handler({method:'POST',headers:{authorization:'Bearer '+token},body:{country:'US'},...overrides},res);
  return {status:res.statusCode,payload,calls,orders};
}
test('unauthorized requests cannot reach Telnyx',async()=>{let r=await request({headers:{}});assert.equal(r.status,401);assert.equal(r.calls,0)});
test('invalid country rejected',async()=>{let r=await request({body:{country:'123'}});assert.equal(r.status,400);assert.equal(r.calls,0)});
test('real inventory response from mocked SDK',async()=>{let r=await request({},async(q)=>{assert.equal(q.filter.country_code,'US');assert.equal(q.filter.limit,10);return {data:[{phone_number:'+12025550123',features:[{name:'voice'}],cost_information:{currency:'USD',monthly_cost:'1.00',upfront_cost:'0.00'}}]}});assert.equal(r.status,200);assert.equal(r.payload.numbers[0].monthlyCost,'1.00');assert.equal(r.payload.numbers[0].number,'+12025550123')});
test('provider failure is not exposed',async()=>{let r=await request({},async()=>{throw Object.assign(new Error('secret test value'),{status:403})});assert.equal(r.status,502);assert.ok(!JSON.stringify(r.payload).includes('secret test value'))});

const num='+12025550123';
const price={currency:'USD',monthlyCost:'1.00',upfrontCost:'0.00'};
const inventory=async q=>{assert.equal(q.filter.phone_number.contains,num.slice(1));return {data:[{phone_number:num,cost_information:{currency:'USD',monthly_cost:'1.00',upfront_cost:'0.00'}}]}};
const activation={action:'activate',country:'US',number:num,confirm:true,price};
test('activation without confirmation does not order',async()=>{let r=await request({body:{...activation,confirm:false}},inventory);assert.equal(r.status,400);assert.equal(r.orders,0)});
test('unknown price does not order',async()=>{let r=await request({body:{...activation,price:{...price,monthlyCost:null}}},inventory);assert.equal(r.status,400);assert.equal(r.orders,0)});
test('price changed or number unavailable does not order',async()=>{let r=await request({body:{...activation,price:{...price,monthlyCost:'0.00'}}},inventory);assert.equal(r.status,409);assert.equal(r.orders,0);r=await request({body:activation},async()=>({data:[]}));assert.equal(r.status,409);assert.equal(r.orders,0)});
test('confirmed matching price submits one mocked order and reports pending',async()=>{let r=await request({body:activation},inventory,async(q)=>{assert.deepEqual(q.phone_numbers,[{phone_number:num}]);return {data:{id:'test-order',status:'pending',phone_numbers:[{phone_number:num}],requirements_met:false}}});assert.equal(r.status,200);assert.equal(r.payload.status,'pending');assert.equal(r.orders,1)});
test('uncertain order response prevents false activation report',async()=>{let r=await request({body:activation},inventory,async()=>{throw new Error('test failure')});assert.equal(r.status,502);assert.equal(r.orders,1);assert.match(r.payload.error,/Confira os pedidos/)});
