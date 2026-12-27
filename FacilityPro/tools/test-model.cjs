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
// 1.0.4: simulate actual page form submissions through the same submit callbacks
ctx.FormData=class {constructor(target){return Object.entries(target);}};
const submit=values=>els.get('editForm').onsubmit({preventDefault(){},target:values});
run("navigate('home')");
let h=els.get('app').innerHTML;
for(const t of ['전체 장비','주의·고장','점검 도래','미완료 작업','교체 검토','부품 재고'])assert(h.includes(t));
assert(!h.includes('정상 장비'));assert(!h.includes('작업 등록'));assert(!h.includes('장비 등록'));
assert.equal((h.match(/class="kpi /g)||[]).length,6);
const aid=run("db.assets.find(a=>a.code==='FAIL').id"),day=run('today');
run("navigate('openworks');recordForm(null,null,true)");
submit({assetId:aid,type:'점검',progress:'부품 대기',deadline:day,date:day,title:'필터 도착 대기',status:'변경 없음',note:'필터 주문',worker:'관리자',vendor:'',part:'',cost:'',nextDue:'2030-01-01',measureName:'',value:'',unit:'',cause:''});
assert.equal(run('db.records.filter(openWork).length'),1);assert.equal(run("db.assets.find(a=>a.code==='FAIL').due"),day);
assert(els.get('app').innerHTML.includes('필터 도착 대기'));
const rid=run('db.records.find(openWork).id');ctx.rid=rid;
run("recordForm(null,rid,false,true)");
submit({assetId:aid,type:'점검',progress:'완료',deadline:day,date:day,title:'필터 도착 대기',status:'정상',note:'교체 완료',worker:'관리자',vendor:'',part:'필터',cost:'5000',nextDue:'2030-01-01',measureName:'',value:'',unit:'',cause:''});
assert.equal(run('db.records.filter(openWork).length'),0);assert.equal(run('db.records.find(r=>r.id===rid).finished'),day);assert.equal(run("db.assets.find(a=>a.code==='FAIL').due"),'2030-01-01');
run("navigate('reviews');reviewForm()");
submit({assetId:aid,reason:'노후',state:'검토중',target:'2030-01-01',budget:'500000',note:'교체 검토'});
assert.equal(run('reviews().filter(activeReview).length'),1);assert(els.get('app').innerHTML.includes('노후'));
run('reviewForm()');submit({assetId:aid,reason:'중복',state:'검토중',target:'',budget:'',note:''});
assert.equal(run('reviews().length'),1);
run("navigate('inventory');partForm()");
submit({name:'필터',spec:'500×500',assetId:aid,place:'창고',unit:'개',qty:'5',min:'2',note:''});
assert.equal(run('parts()[0].qty'),5);assert(els.get('app').innerHTML.includes('필터'));
run("stockForm(parts()[0].id)");submit({kind:'출고',qty:'4',date:day,note:'필터 교체'});
assert.equal(run('parts()[0].qty'),1);assert(els.get('app').innerHTML.includes('부족'));
run("stockForm(parts()[0].id)");submit({kind:'출고',qty:'2',date:day,note:'초과'});assert.equal(run('parts()[0].qty'),1);
run("stockForm(parts()[0].id)");submit({kind:'입고',qty:'3',date:day,note:'자동 반영'});assert.equal(run('parts()[0].qty'),4);
run("stockHistory(parts()[0].id)");assert(els.get('overlay').innerHTML.includes('필터 교체'));
assert(run('valid(db)'));assert(run('valid({version:1,assets:db.assets,records:db.records})'));
run('backup()');const finalBackup=outputs.at(-1)[1];assert.equal(JSON.parse(finalBackup).parts[0].qty,4);assert.equal(JSON.parse(finalBackup).reviews.length,1);
run('commit(fresh())');ctx.restore=finalBackup;run('receiveImport(restore)');assert.equal(run('parts()[0].qty'),4);assert.equal(run('reviews().length'),1);
console.log('PASS: six cards, legacy backup compatibility, pending-to-completed work, review deduplication, stock receiving/issuing/overdraw prevention, new-data backup and restore');

// 1.0.8: common registration + schedule / completed reports
ctx.Native.printReport=(name,html)=>outputs.push([name,html,'print']);
run("setStatus('이상')");assert.equal(run('page'),'issues');assert(els.get('app').innerHTML.includes('작업 등록'));assert(!els.get('app').innerHTML.includes('assetForm()'));
const qtyBefore=run('db.assets.length'),recordBefore=run('db.records.length');run('issueForm()');
assert(els.get('overlay').innerHTML.includes('등록된 장비 선택'));assert(els.get('overlay').innerHTML.includes('급수펌프'));
const f={assetId:'',type:'고장',status:'고장',title:'고장 확인',date:day,deadline:'',note:'진동 이상',progress:'완료',worker:'관리자',measureName:'',value:'',nextDue:'',cost:'1000',vendor:'',cause:'',part:'',unit:''};
submit(f);assert.equal(run('db.records.length'),recordBefore);
const existing=run("db.assets.find(a=>a.code==='MP-001').id");ctx.existing=existing;
submit({...f,assetId:existing});
assert.equal(run('db.assets.length'),qtyBefore);assert.equal(run('asset(existing).status'),'고장');assert.equal(run('db.records.length'),recordBefore+1);
assert(run("db.records.some(r=>r.assetId===existing&&r.title==='고장 확인'&&openWork(r))"));
assert(run("scheduleEntries().some(r=>r.assetId===existing&&r.subject==='고장 확인'&&r.date===today)"));
run("setScheduleFilter('전체')");assert(els.get('app').innerHTML.includes('고장 확인'));assert(els.get('app').innerHTML.includes('보고서'));
run("navigate('openworks')");assert(els.get('app').innerHTML.includes('고장 확인'));
const fault=run("db.records.find(r=>r.title==='고장 확인').id");ctx.fault=fault;
run("recordForm(existing,fault,false,true)");submit({...f,assetId:existing,status:'정상',progress:'완료'});
assert.equal(run('asset(existing).status'),'정상');assert(!run("db.records.some(r=>r.id===fault&&openWork(r))"));
assert(!run("scheduleEntries().some(r=>r.id===fault)"));
assert.equal(run("db.records.find(r=>r.id===fault).finished"),day);
run("navigate('records')");assert(els.get('app').innerHTML.includes('완료 작업 보고서'));
assert.deepEqual(Array.from(run("periodBounds('주','2026-12-21')")),['2026-12-21','2026-12-27']);
assert.deepEqual(Array.from(run("periodBounds('월','2026-12-21')")),['2026-12-01','2026-12-31']);
assert(run("buildReport('completed','일',today,today).rows.some(r=>r.join(' ').includes('고장 확인'))"));
assert(!run("buildReport('schedule','주',today,today).rows.some(r=>r.join(' ').includes('고장 확인'))"));
run("reportPreview('completed','일',today,today);printPeriodReport()");
assert(outputs.at(-1)[1].includes('완료 작업 보고서'));assert(outputs.at(-1)[1].includes('고장 확인'));assert(outputs.at(-1)[1].includes('보고기간'));
console.log('PASS: unified fault registration, automatic pending and dated scheduling, completion transition, weekly/monthly periods, report preview/export');

// 1.0.9: reproduce legacy status/type mismatch, delete, and exclude normal assets.
run("commit({...fresh(),assets:[{id:'a1',name:'AHU-G1',code:'A1',status:'고장'},{id:'a2',name:'AHU-G2',code:'A2',status:'정상'}],records:[{id:'r1',assetId:'a1',date:today,type:'정비',status:'고장',title:'고장 등록',progress:'접수',cost:'1000'},{id:'r2',assetId:'a2',date:today,type:'정비',status:'정상',title:'정상 정비',cost:'2000'}]})");
run("navigate('report')");
assert.equal(run('statistics().rs.length'),2);assert.equal(run('statistics().faults.length'),1);
assert.equal(run('statistics().rank.length'),1);assert(els.get('app').innerHTML.includes('AHU-G1'));assert(!els.get('app').innerHTML.includes('AHU-G2'));
run("showFaultRecords()");assert(els.get('app').innerHTML.includes('고장 등록'));assert(!els.get('app').innerHTML.includes('정상 정비'));
run("deleteRecord('r2');navigate('report')");assert.equal(run('statistics().rs.length'),1);assert.equal(run('statistics().faults.length'),1);assert.equal(run('cost(statistics().rs)'),1000);
run("deleteRecord('r1')");assert.equal(run('statistics().rs.length'),0);assert.equal(run('statistics().faults.length'),0);assert.equal(run('statistics().rank.length'),0);assert.equal(run("asset('a1').status"),'미확인');
assert.equal(JSON.parse(saved).records.length,0);
run("recordForm('a2')");
submit({...f,assetId:'a2',type:'정비',status:'고장',title:'신규 고장',progress:'접수'});
assert.equal(run('statistics().faults.length'),1);assert.equal(run("db.records[0].type"),'고장');assert.equal(run("asset('a2').status"),'고장');assert.equal(run("db.records[0].previousStatus"),'정상');
run("deleteRecord(db.records[0].id)");assert.equal(run("asset('a2').status"),'정상');assert.equal(run('statistics().rs.length'),0);assert.equal(run('statistics().rank.length'),0);
run("commit({...db,assets:db.assets.map(a=>a.id==='a1'?{...a,status:'고장'}:a)})");run("navigate('report')");assert.equal(run('statistics().unrecorded'),1);assert.equal(run('statistics().faults.length'),0);assert(els.get('app').innerHTML.includes('고장 이력 미등록 1대'));assert(!els.get('app').innerHTML.includes('AHU-G2'));
console.log('PASS: legacy fault classification; current-only fault separated; actual deletion persisted; status restored; no normal-only equipment in fault ranking');

// 1.0.10: independently mute a periodic inspection and a work deadline.
run("commit({...fresh(),assets:[{id:'p1',name:'정기점검 설비',code:'P1',status:'정상',due:'2020-01-01'},{id:'p2',name:'고장 설비',code:'P2',status:'고장'}],records:[{id:'w1',assetId:'p2',date:'2020-01-02',deadline:'2020-01-03',type:'고장',title:'수리 예정',progress:'접수'}]})");
run("navigate('schedule')");assert.equal(run('scheduleEntries().length'),2);assert.equal(run('scheduleEntries().filter(scheduleAlertEnabled).length'),2);assert.equal((els.get('app').innerHTML.match(/type="checkbox" checked/g)||[]).length,2);
run("toggleScheduleAlert('r','w1','2020-01-03',false)");assert.equal(run('scheduleEntries().length'),2);assert.equal(run('db.records.filter(openWork).length'),1);assert.equal(run('scheduleEntries().filter(scheduleAlertEnabled).length'),1);assert.equal(JSON.parse(saved).records[0].reminderMutedDate,'2020-01-03');assert(els.get('app').innerHTML.includes('알림 꺼짐'));
run("toggleScheduleAlert('a','p1','2020-01-01',false)");assert.equal(run('scheduleEntries().filter(scheduleAlertEnabled).length'),0);assert.equal(run("buildReport('schedule','월','2020-01-01','2020-01-31').rows.length"),2);assert.equal(JSON.parse(saved).assets[0].reminderMutedDate,'2020-01-01');
const mutedBackup=saved;run('commit(fresh())');ctx.restore=mutedBackup;run('receiveImport(restore)');assert.equal(run('scheduleEntries().filter(scheduleAlertEnabled).length'),0);
run("toggleScheduleAlert('r','w1','2020-01-03',true)");assert.equal(run('scheduleEntries().filter(scheduleAlertEnabled).length'),1);
run("commit({...db,assets:db.assets.map(a=>a.id==='p1'?{...a,due:'2030-01-01'}:a)})");assert.equal(run('scheduleEntries().filter(scheduleAlertEnabled).length'),2);
run("toggleScheduleAlert('a','p1','2020-01-01',false)");assert.equal(run('scheduleEntries().filter(scheduleAlertEnabled).length'),2);
console.log('PASS: per-schedule alert checkbox, independent mute, retained overdue entries and reports, backup/restore, re-enable, changed date defaults to on');
