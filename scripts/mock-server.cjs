// Local integration fixture only. Never deploy this as MoonTV.
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
let records = {}, favorites = {};
const movie = { id:'test1',title:'猫影电视 · 播放测试',source:'fixture',source_name:'本机测试线路',year:'2026',poster:'',desc:'这是模拟数据，用于验证登录、选集、播放和进度同步。',episodes:['https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4','https://storage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4'] };
const logPath=path.join(__dirname,'..','test-evidence','api-events.jsonl');
fs.mkdirSync(path.dirname(logPath),{recursive:true});
http.createServer(async(req,res)=>{
 const url=new URL(req.url,'http://localhost'); let body=''; for await(const chunk of req)body+=chunk;
 fs.appendFileSync(logPath,JSON.stringify({time:new Date().toISOString(),method:req.method,path:url.pathname,authenticated:req.headers.cookie==='auth=fixture'})+'\n');
 res.setHeader('Content-Type','application/json');
 if(url.pathname==='/api/login'){res.setHeader('Set-Cookie','auth=fixture; Path=/');res.end('{"ok":true}');return;}
 if(req.headers.cookie!=='auth=fixture'){res.writeHead(401);res.end('{"error":"请先登录"}');return;}
 if(url.pathname==='/api/search'||url.pathname==='/api/enhanced/search')res.end(JSON.stringify({results:[movie]}));
 else if(url.pathname==='/api/detail'||url.pathname==='/api/enhanced/detail')res.end(JSON.stringify(movie));
 else if(url.pathname.startsWith('/api/enhanced/douban'))res.end(JSON.stringify({code:200,list:[{title:movie.title,id:movie.id,poster:'',year:'2026',rate:'8.0'}]}));
 else if(url.pathname==='/api/enhanced/followings')res.end('{}');
 else if(['/api/playrecords','/api/favorites'].includes(url.pathname)){
  const target=url.pathname.endsWith('favorites')?favorites:records;
  if(req.method==='POST'){const data=JSON.parse(body);target[data.key]=data.record||data.favorite;res.end('{"success":true}');}
  else res.end(JSON.stringify(target));
 }else{res.writeHead(404);res.end('{"error":"Not found"}');}
}).listen(3299,'127.0.0.1',()=>console.log('TV integration fixture http://127.0.0.1:3299'));
