// standalone phase 0 numerical reference experiments; no game dependencies
function phase0(){
  let checks=0;const results={};const ok=(v,msg)=>{if(!v)throw Error(msg);checks++};const near=(a,b,t=1e-8)=>ok(Math.abs(a-b)<=t*Math.max(1,Math.abs(a),Math.abs(b)),`${a} != ${b}`);
  const c=2*Math.PI/60;
  function solve(A,B,target,T,P){if(![A,B,target,T,P].every(x=>Number.isFinite(x)&&x>=0))throw Error("invalid mechanical input");if(P===0||T===0||target===0||A>T)return 0;let lo=0,hi=target;const fits=n=>A+B*n<=T&&c*n*(A+B*n)<=P;if(fits(hi))return hi;for(let k=0;k<56;k++){let m=lo+(hi-lo)/2;if(fits(m))lo=m;else hi=m}return lo;}
  const n=solve(8,.04,300,40,200), tau=8+.04*n;near(c*n*tau,200);near(n,2*(200/c)/(8+Math.hypot(8,2*Math.sqrt(.04*200/c))));
  near(solve(0,0,300,40,200),300);near(solve(0,0,300,40,0),0);near(solve(9,0,300,8,1000),0);near(solve(8,0,300,8,1000),300);near(solve(8,.04,300,8,1000),0);near(solve(8,.04,300,10,10000),50);near(solve(0,.04,300,40,0),0);
  const branch=[{A:3,B:.01},{A:5,B:.03}];near(branch.reduce((s,x)=>s+x.A+x.B*n,0),tau);near(branch.reduce((s,x)=>s+c*n*(x.A+x.B*n),0),200);near(solve(0,0,300,40,200),300);
  //root-first propagation on a tree, separate direct overload and stress
  function failures(nodes,n){let failed=new Set(),stress=[];for(let i=0;i<nodes.length;i++){let x=nodes[i],p=x.parent;stress[i]=(p<0?0:stress[p])+x.k*(.7*x.t/x.T+.3*n/x.N);if((p>=0&&failed.has(p))||x.t>x.T||n>x.N||stress[i]>=x.S)failed.add(i)}return {first:[...failed].filter(i=>!failed.has(nodes[i].parent)),stress};}
  let f=failures([{parent:-1,t:12,T:10,N:100,S:99,k:1},{parent:0,t:6,T:5,N:100,S:99,k:1},{parent:-1,t:5,T:10,N:100,S:99,k:1},{parent:2,t:4,T:10,N:100,S:.9,k:1}],60);ok(f.first.join(",")==="0,3","rootmost failures");near(f.stress[2],.53);near(f.stress[3],.99);
  results.mechanical={rpm:n,torque:tau,power:c*n*tau,branchTorques:branch.map(x=>x.A+x.B*n),rootmostFailures:f.first,stress:f.stress};
  function topology(vertices,edges){const adj=vertices.map(()=>[]);for(const [a,b,ab,ba] of edges){adj[a].push([b,ab]);adj[b].push([a,ba])}let seen=new Set(),out=[];for(let i=0;i<vertices.length;i++){if(seen.has(i))continue;let q=[i];seen.add(i);for(let k=0;k<q.length;k++)for(let [j] of adj[q[k]])if(!seen.has(j)){seen.add(j);q.push(j)}let sources=q.filter(j=>vertices[j].source),edgeCount=q.reduce((s,j)=>s+adj[j].length,0)/2;let status=edgeCount!==q.length-1?"cycle":sources.length>1?"multiple-sources":sources.length===0?"unpowered":"valid",order=[];if(status==="valid"){let walk=[[sources[0],-1]];for(let k=0;k<walk.length;k++){let [u,p]=walk[k];order.push(vertices[u].id);for(let [v,allowed] of adj[u])if(v!==p){if(!allowed){status="blocked";break}walk.push([v,u])}if(status!=="valid")break}}out.push({status,order:status==="valid"?order:[]})}return out;}
  const verts=[{id:"s",source:true},{id:"split"},{id:"horizontal"},{id:"vertical"},{id:"load"},{id:"other",source:true}], edges=[[0,1,true,false],[1,2,true,false],[2,4,true,false],[5,3,true,false]];
  const t=topology(verts,edges);ok(t.every(x=>x.status==="valid")&&t.length===2,"independent junction axes");ok(topology(verts,[...edges,[1,4,true,false]])[0].status==="cycle","merge cycle");ok(topology(verts,[...edges,[5,2,true,false]])[0].status==="multiple-sources","two sources");ok(topology([{id:"x"},{id:"y"},{id:"z"}],[[0,1,true,true],[1,2,true,true],[2,0,true,true]])[0].status==="cycle","source-free cycle");ok(topology([{id:"x"},{id:"y"}],[[0,1,true,true]])[0].status==="unpowered","source free");ok(topology([{id:"s",source:true},{id:"x"},{id:"y"}],[[0,1,true,false],[2,1,true,false]])[0].status==="blocked","reverse blocked");
  const perm=[5,3,4,1,0,2],mapped=perm.map(i=>verts[i]),me=edges.slice().reverse().map(([a,b,ab,ba])=>[perm.indexOf(a),perm.indexOf(b),ab,ba]);ok(JSON.stringify(topology(mapped,me).map(x=>x.order.join(",")).sort())===JSON.stringify(t.map(x=>x.order.join(",")).sort()),"order independence");results.topology=t;
  const pressure=(v,q=v.q)=>{let u=q/v.V;return v.gas?v.K*u:v.K*(Math.min(u,1)+v.stiff*Math.max(0,u-1))};
  const slope=v=>v.K*(v.gas?1:Math.max(1,v.stiff))/v.V;
  function step(v,e,dt){
    const p=v.map(x=>pressure(x)), sum=v.map(()=>0);for(const [i,j,g] of e){sum[i]+=g;sum[j]+=g}
    let lambda=Math.max(0,...v.map((x,i)=>slope(x)*sum[i]));let scale=lambda*dt>.5?.5/(lambda*dt):1;
    let proposals=[],out=v.map(()=>0),inc=v.map(()=>0),choice=v.map(x=>x.q>0?x.type:null);
    for(const [i,j,g,dir=0] of e){let a=i,b=j;if(p[a]<p[b]){if(dir===1)continue;[a,b]=[b,a]}else if(dir===-1)continue;
      let x=dt*scale*g*(p[a]-p[b]);if(x<=0||v[a].q<=0||!v[a].type)continue;proposals.push([a,b,x,v[a].type]);}
    //empty chambers choose largest aggregate proposal, lexical id tie break
    const totals=v.map(()=>new Map());for(const [a,b,x,type] of proposals)if(v[b].q===0&&(!v[b].filter||v[b].filter===type))totals[b].set(type,(totals[b].get(type)||0)+x);
    for(let i=0;i<v.length;i++)if(!choice[i]&&totals[i].size)choice[i]=[...totals[i]].sort((a,b)=>b[1]-a[1]||(a[0]<b[0]?-1:1))[0][0];
    proposals=proposals.filter(([a,b,x,type])=>choice[b]===type&&(!v[b].filter||v[b].filter===type));
    for(const [a,b,x] of proposals){out[a]+=x;inc[b]+=x}
    let d=v.map(()=>0);for(const [a,b,x] of proposals){const f=x*Math.min(1,v[a].q/out[a],(v[b].C-v[b].q)/inc[b]);d[a]-=f;d[b]+=f;}
    for(let i=0;i<v.length;i++){let q=v[i].q+d[i];ok(q>=-1e-9&&q<=v[i].C+1e-9,"quantity bounds");v[i].q=q;v[i].type=q>0?choice[i]:null;}
    return scale;
  }
  function node(q,V=1,gas=true,C=10,type="steam",K=1,stiff=8){return {q,V,gas,C,type:q>0?type:null,K,stiff}}
  function caseRun(name,v,e,dt,steps,expected=true){let total=v.reduce((s,x)=>s+x.q,0),min=Math.min(...v.map(x=>pressure(x))),max=Math.max(...v.map(x=>pressure(x)));for(let k=0;k<steps;k++){step(v,e,dt);near(v.reduce((s,x)=>s+x.q,0),total);const pp=v.map(x=>pressure(x));ok(Math.min(...pp)>=min-1e-8&&Math.max(...pp)<=max+1e-8,"global pressure envelope");}let p=v.map(x=>pressure(x));if(expected)ok(Math.max(...p)-Math.min(...p)<1e-6,name+" equilibrium");return {name,total,quantity:v.map(x=>+x.q.toFixed(8)),pressureRange:[Math.min(...p),Math.max(...p)]}}
  const cases=[caseRun("equal",[node(2),node(0)],[[0,1,1]],.1,200),caseRun("unequal",[node(4,1),node(0,3)],[[0,1,1]],.1,400),caseRun("branch",[node(4),node(0),node(0),node(0)],[[0,1,1],[0,2,1],[0,3,1]],.1,500),caseRun("merge",[node(3),node(5),node(0)],[[0,2,1],[1,2,1]],.1,500),caseRun("cycle",[node(4),node(0),node(0)],[[0,1,1],[1,2,1],[2,0,1]],.2,200),caseRun("stiff-liquid",[node(3,1,false,4),node(0,2,false,4)],[[0,1,10]],2,500),caseRun("full-limit",[node(4),node(.99,1,true,1)],[[0,1,1]],.2,100,false),caseRun("nearly-empty",[node(.00001),node(0)],[[0,1,1000]],10,50),caseRun("large-delta",[node(8),node(0)],[[0,1,100]],10,100)];
  let many=Array.from({length:33},(_,i)=>node(i===0?8:0)),links=Array.from({length:32},(_,i)=>[0,i+1,1]);let star=caseRun("high-degree",many,links,.5,5000);cases.push({name:star.name,total:star.total,pressureRange:star.pressureRange});near(cases[0].quantity[0],1);near(cases[1].quantity[0],1);near(cases[1].quantity[1],3);
  let mixed=[node(4,1,true,10,"water"),node(4,1,true,10,"steam"),node(0)];step(mixed,[[0,2,1],[1,2,1]],.1);ok(mixed[2].type==="steam","tie selection");near(mixed[0].q,4);let reversed=[node(4,1,true,10,"water"),node(4,1,true,10,"steam"),node(0)];step(reversed,[[1,2,1],[0,2,1]],.1);near(reversed[2].q,mixed[2].q);ok(reversed[2].type===mixed[2].type,"tie order");results.fluid=cases;results.incompatible={type:mixed[2].type,quantity:mixed[2].q};
  //use a common extraction coefficient and rationalized inverse
  function conversion(Q,V,K,eta,Ke,pMin,qMax,dt,W){let a=K/V,C=eta*Ke*a;let xMax=Math.max(0,Math.min(Q-pMin/a,qMax*dt,Q));let budget=C*xMax*(Q-xMax/2);if(C<=0||Q<=0||dt<=0||W<=0)return {budget:Math.max(0,budget),x:0};if(W>budget+1e-9)throw Error("work exceeds budget");let z=W/C;return {budget,x:Math.min(xMax,2*z/(Q+Math.sqrt(Math.max(0,Q*Q-2*z))))};}
  const cv=conversion(10,5,2,.8,3,1,4,.5,9);near(cv.budget,17.28);near(.8*3*.4*cv.x*(10-cv.x/2),9);ok(cv.x<2,"actual demand");near(conversion(10,5,2,0,3,1,4,.5,0).x,0);near(conversion(0,5,2,.8,3,1,4,.5,0).budget,0);near(conversion(10,5,2,.8,3,5,4,.5,0).budget,0);near(conversion(10,5,2,.8,3,1,4,.5,0).x,0);let s=solve(1,.01,100,20,cv.budget/.5),W=c*s*(1+.01*s)*.5;let actual=conversion(10,5,2,.8,3,1,4,.5,W);near(.8*3*.4*actual.x*(10-actual.x/2),W);ok(actual.x<=2,"intake cap");results.conversion={...cv,mechanicalRPM:s,work:W,coupledSteam:actual.x};
  //same physical duration, different subdivisions; equilibrium is the invariant, not exact transient path
  let subdiv=[];for(const dt of [.02,.05,.1,.5]){let v=[node(2),node(0)];for(let k=0;k<20/dt;k++)step(v,[[0,1,1]],dt);subdiv.push({dt,p0:pressure(v[0]),p1:pressure(v[1])});near(v[0].q,1,1e-7)}results.subdivisions=subdiv;
  //small reference benchmark without game/rendering
  results.benchmark=[];for(const count of [256,1024,4096]){let v=Array.from({length:count},(_,i)=>node(i%2?0:2)),e=Array.from({length:count-1},(_,i)=>[i,i+1,1]);let start=Date.now();for(let k=0;k<100;k++)step(v,e,.016);let ms=Date.now()-start;near(v.reduce((s,x)=>s+x.q,0),count);results.benchmark.push({chambers:count,edges:e.length,steps:100,ms})}
  return {checks,results}
}
console.log(JSON.stringify(phase0(),null,2));
