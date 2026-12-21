const assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm'),path=require('node:path');
const html=fs.readFileSync(path.resolve(__dirname,'../app/src/main/assets/index.html'),'utf8'),source=html.split('<script>')[1].split('</script>')[0];let saved='',outputs=[],els=new Map(),callbacks={};
const document={getElementById:id=>{if(!els.has(id))els.set(id,{innerHTML:'',value:'',classList:{toggle(){}}});return els.get(id)},body:{classList:{toggle(){}}}};
const ctx={document,Native:{load:()=>saved,save:s=>(saved=s,true),exportFile:(...args)=>outputs.push(args)},console,window:{scrollTo(){}},confirm:()=>true,alert:m=>{throw Error(m)},setTimeout:()=>0,clearTimeout:()=>{},Date,Math};vm.createContext(ctx);const run=s=>vm.runInContext(s,ctx);run(source);
run("assetForm()"); // remove this line if strict context
run("receiveImport('장비명,관리번호,분류,위치\\n급수펌프,MP-001,기계,B2\\n중복,MP-001,기계,B2')");assert.equal(run('db.assets.length'),1);
run("recordForm(db.assets[0].id)");let form=els.get('editForm');assert.equal(typeof form.onsubmit,'function');
// Native bridge persistence and calculations
run("commit({...db,records:[{id:uid(),assetId:db.assets[0].id,date:today,type:'점검',title:'전류 측정',value:'12.3',measureName:'전류',unit:'A',cost:20000}]})");
assert.equal(run('cost(db.records)'),20000);assert.equal(run('db.records.length'),1);assert(run("measurements(db.records).includes('12.3')"));assert(run("detail.call(null).length>0"));
run("backup()");assert.equal(outputs[0][2],'application/json');const backup=outputs[0][1];assert.equal(JSON.parse(backup).records.length,1);
run("commit(fresh())");ctx.restore=backup;run("receiveImport(restore)");assert.equal(run('db.records.length'),1);assert.equal(run('db.assets.length'),1);
run("exportRecords()");assert(outputs[1][1].includes('전류 측정'));
assert.equal(run("valid({...db,assets:[...db.assets,db.assets[0]]})"),false);
for(const page of ['home','assets','records','schedule','report','settings'])run("navigate('"+page+"')");
console.log('PASS: CSV import and deduplication, persisted record, measurements, annual cost, backup/restore, report export, screen rendering');
// Dashboard glanceability and status routing
run("commit({...db,assets:[...db.assets.map(a=>({...a,status:'정상',due:''})),{id:uid(),name:'고장 테스트',code:'FAIL',category:'기계',status:'고장',due:today}]})");
run("navigate('home')");
assert(els.get('app').innerHTML.includes('kpi red'));
assert(els.get('app').innerHTML.includes('kpi amber'));
assert(!els.get('app').innerHTML.includes('장비 바로가기'));assert(!els.get('app').innerHTML.includes('확인할 업무'));assert(!els.get('app').innerHTML.includes('최근 작업'));
run("setStatus('이상')");assert(els.get('app').innerHTML.includes('고장 테스트'));assert(!els.get('app').innerHTML.includes('급수펌프'));
console.log('PASS: status dashboard, equipment shortcut and alert filter');

run("setScheduleFilter('도래')");assert(els.get('app').innerHTML.includes('고장 테스트'));assert(!els.get('app').innerHTML.includes('급수펌프'));run("openAsset(db.assets.find(a=>a.code==='FAIL').id);returnToList()");assert.equal(run('scheduleFilter'),'도래');console.log('PASS: simplified home, due-only schedule and preserved list filter');
