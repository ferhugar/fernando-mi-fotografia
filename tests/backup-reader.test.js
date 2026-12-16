const assert=require('node:assert/strict');
const fs=require('node:fs');const os=require('node:os');const path=require('node:path');
require('../assets/backup-reader.js');
const photo=(id,data='data:image/jpeg;base64,AAAA')=>({id,name:'Foto ñ 🌙 "texto" \\',cat:'Sin filtro',data,notes:'{ } [ ] y "comillas"',extra:{list:[1,2]}});
(async()=>{
 const a=photo('a'),b=photo('b','data:image/png;base64,BBBB');
 const input={version:2,photos:[a,b],cover:b.data};
 let found=[],cover;
 assert.deepEqual(await scanPortfolioBackup(new Blob([JSON.stringify(input)]),{photo:x=>found.push(x),cover:v=>cover=v}),{count:2,version:2,coverSeen:true});
 assert.deepEqual(found,[a,b]);assert.equal(cover,b.data);
 assert.equal((await scanPortfolioBackup(new Blob([JSON.stringify([a])]))).count,1);
 for(const invalid of [{version:3,photos:[a]}, {version:2,photos:[a,a]}, {version:2,photos:[{...a,data:'bad'}]}, {version:2,photos:[a],cover:'bad'}]){
   await assert.rejects(scanPortfolioBackup(new Blob([JSON.stringify(invalid)])));
 }
 await assert.rejects(scanPortfolioBackup(new Blob([JSON.stringify(input).slice(0,-1)])));
 // Disk-backed synthetic backup of about 437 MB, deliberately crosses 1 MB read boundaries.
 const file=path.join(os.tmpdir(),'premium-test-'+process.pid+'.json');const fd=fs.openSync(file,'w+');
 try{
   fs.writeSync(fd,'{"version":2,"photos":[');
   const payload='data:image/jpeg;base64,'+'A'.repeat(5390000);
   for(let i=0;i<81;i++)fs.writeSync(fd,(i?',':'')+JSON.stringify(photo('photo-'+i,payload)));
   fs.writeSync(fd,'],"cover":""}');
   const size=fs.fstatSync(fd).size;
   const diskBlob={size,slice:(start,end)=>({arrayBuffer:async()=>{const buf=Buffer.alloc(end-start);const n=fs.readSync(fd,buf,0,buf.length,start);assert.equal(n,buf.length);return buf.buffer.slice(buf.byteOffset,buf.byteOffset+buf.byteLength);}})};
   let counter=0;
   const result=await scanPortfolioBackup(diskBlob,{photo:(x,n)=>{assert.equal(x.id,'photo-'+(n-1));assert.equal(x.data.length,payload.length);counter++;}});
   assert.equal(result.count,81);assert.equal(counter,81);
   console.log('Importador: 81 fichas, '+size+' bytes verificados, lectura incremental correcta.');
 }finally{fs.closeSync(fd);fs.unlinkSync(file);}
 console.log('También comprobados JSON truncado, ID duplicado, imágenes inválidas, portada, caracteres y estructura.');
})().catch(e=>{console.error(e);process.exit(1)});
