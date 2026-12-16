/* Only runs inside the local, network-isolated Android WebView. */
(function(){
  'use strict';
  const native=window.AndroidPremium;if(!native)return;
  const wait=ms=>new Promise(r=>setTimeout(r,ms));
  let exporting=false,restoring=false;
  const dialog=document.createElement('dialog');
  dialog.style.cssText='max-width:90vw;width:390px;background:#1a1c20;color:#fff;border:1px solid #8a929c;border-radius:16px;padding:24px';
  const title=document.createElement('h2'),message=document.createElement('p'),close=document.createElement('button');
  title.style.marginTop='0';message.setAttribute('role','status');close.textContent='Cerrar';close.onclick=()=>dialog.close();
  dialog.append(title,message,close);document.body.append(dialog);
  dialog.addEventListener('cancel',e=>{if(restoring||exporting)e.preventDefault()});
  function progress(t,m){title.textContent=t;message.textContent=m;close.hidden=true;if(!dialog.open)dialog.showModal();}
  function result(m){message.textContent=m;close.hidden=false;}
  function checked(ok){if(!ok)throw Error('No se pudo escribir el archivo. Comprueba el espacio disponible.');}
  async function begin(name,mime,zip){
    if(exporting||restoring)throw Error('Hay otra operación en curso.');
    exporting=true;progress('Guardar copia','Elige la carpeta y el nombre del archivo.');
    checked(native.beginSave(name,mime,zip));
    let state;while((state=native.saveStatus())==='waiting')await wait(250);
    if(state==='cancelled')return false;if(state!=='ready')throw Error('No se pudo abrir el archivo de destino.');
    return true;
  }
  function base64(blob){return new Promise((ok,no)=>{const reader=new FileReader();reader.onload=()=>ok(reader.result.split(',')[1]);reader.onerror=no;reader.readAsDataURL(blob);});}
  async function writeBlob(blob){
    for(let i=0;i<blob.size;i+=196608){checked(native.writeChunk(await base64(blob.slice(i,i+196608))));if(i%(196608*8)===0)await wait(0);}
  }
  async function writeText(text){await writeBlob(new Blob([text]));}
  async function writeImage(data){
    const start=data.indexOf(',')+1;
    for(let i=start;i<data.length;i+=262144){checked(native.writeChunk(data.slice(i,i+262144)));if((i-start)%(262144*8)===0)await wait(0);}
  }
  async function saveFile(name,mime,zip,writer){
    if(exporting||restoring){alert('Espera a que termine la operación actual.');return;}
    try{if(!await begin(name,mime,zip)){result('Guardado cancelado. No se han modificado tus fotografías.');return;}
      await writer();checked(native.finishSave());result('Archivo guardado correctamente. Tu colección no se ha modificado.');
    }catch(e){native.cancelSave();result('No se completó el guardado: '+e.message+'. Si se creó un archivo parcial, no lo uses como copia.');}
    finally{exporting=false;}
  }
  // Existing photo, signed photo and PDF download links use the system file picker.
  const click=HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click=function(){
    if(this.download&&/^(blob:|data:)/.test(this.href)){
      const href=this.href,name=this.download,blobPromise=/^blob:/.test(href)?fetch(href).then(r=>r.blob()):null;
      saveFile(name,'application/octet-stream',false,async()=>{if(/^data:image\//.test(href))await writeImage(href);else await writeBlob(await (blobPromise||fetch(href).then(r=>r.blob())));});
      return;
    }
    return click.apply(this,arguments);
  };
  window.open=function(url){native.openExternal(String(url));return null;};
  downloadSafeBackup=function(p){
    saveFile('mi-portafolio-android-'+new Date().toISOString().slice(0,10)+'.json','application/json',false,async()=>{
      await writeText('{"version":2,"photos":[');
      for(let i=0;i<p.photos.length;i++){message.textContent='Guardando foto '+(i+1)+' de '+p.photos.length;await writeText((i?',':'')+JSON.stringify(p.photos[i]));}
      await writeText('],"cover":'+JSON.stringify(p.cover||'')+'}');
    });
  };
  $('exportFolders').onclick=()=>{
    if(!all.length){alert('No hay fotografías');return;}
    const photos=all.slice(),clean=v=>String(v||'Sin categoría').replace(/[\\/:*?"<>|\u0000-\u001f]/g,'-').replace(/^\.+|\.+$/g,'').trim().slice(0,150)||'Sin categoría';
    saveFile('PORTAFOLIO.zip','application/zip',true,async()=>{
      const used=new Set();
      for(let i=0;i<photos.length;i++){
        const x=photos[i],mime=x.data.match(/^data:([^;,]+)/)?.[1],ext=({'image/jpeg':'jpg','image/png':'png','image/webp':'webp','image/gif':'gif','image/heic':'heic','image/heif':'heif','image/avif':'avif'})[mime]||'img';
        const folder='PORTAFOLIO/'+clean(x.theme)+'/'+clean(x.cat)+'/',name=clean(x.name||'Foto '+(i+1)).replace(/\.[a-z0-9]{2,5}$/i,'');
        let path=folder+name+'.'+ext,n=2;while(used.has(path))path=folder+name+' ('+n+++').'+ext;used.add(path);
        message.textContent='Exportando '+(i+1)+' de '+photos.length;
        checked(native.startZipEntry(path));await writeImage(x.data);checked(native.endZipEntry());
      }
    });
  };
  // Two passes: verify the entire archive first, then insert without replacing existing IDs.
  $('json').onchange=async e=>{
    const f=e.target.files[0];e.target.value='';if(!f)return;
    if(restoring||exporting||!driveDbReady){alert('Espera a que termine la operación actual.');return;}
    restoring=true;let inserted=0,skipped=0,conflicts=0,coverRestored=false,coverConflict=false;
    progress('Restaurar portafolio','Comprobando la copia completa. No cierres la aplicación.');
    try{
      const meta=await scanPortfolioBackup(f,{photo:(x,n)=>{if(!cats.includes(x.cat))throw Error('Filtro no reconocido: '+x.cat);message.textContent='Verificando fotografía '+n;}});
      if(!confirm('Copia válida: '+meta.count+' fotografías. ¿Importar sin borrar ni sobrescribir las existentes?')){result('Importación cancelada.');return;}
      const existing=new Map(all.map(x=>[x.id,x]));
      const add=x=>transact('add',x);
      await scanPortfolioBackup(f,{
        photo:async(x,n)=>{
          message.textContent='Restaurando '+n+' de '+meta.count+' · '+inserted+' añadidas';
          if(existing.has(x.id)){const prev=existing.get(x.id);if(sameValue(prev,x))skipped++;else conflicts++;return;}
          try{await add(x);}catch(err){if(err&&err.name==='ConstraintError'){conflicts++;return;}throw err;}
          existing.set(x.id,x);all.push(x);inserted++;await wait(0);
        },
        cover:async c=>{if(!c)return;if(cover){if(cover!==c)coverConflict=true;return;}await add({id:'__cover__',data:c});cover=c;coverRestored=true;}
      });
      current='Todas';showCover();render();
      result('Copia restaurada: '+inserted+' añadidas, '+skipped+' ya presentes, '+conflicts+' conflictos conservados sin sobrescribir. '+(coverRestored?'Portada recuperada. ':coverConflict?'Portada existente conservada. ':'')+'Total local: '+all.length+'. Conserva el JSON original.');
    }catch(err){
      showCover();render();result('Importación no completada: '+err.message+'. '+inserted+' fotos guardadas correctamente; puedes reintentar sin duplicarlas. No se ha borrado ningún original.');
    }finally{restoring=false;}
  };
  // Google OAuth does not run in this embedded, offline-only edition.
  panel.replaceChildren();
  const dh=document.createElement('h3');dh.textContent='Google Drive · copia manual';
  const dp=document.createElement('p');dp.textContent='Esta edición Android guarda las fotos localmente. Para sincronizar con Drive, utiliza tu edición web y exporta o importa el JSON. Esta aplicación no solicita credenciales de Google.';
  const wb=document.createElement('button');wb.textContent='Abrir Mi Fotografía web';wb.onclick=()=>native.openExternal('https://ferhugar.github.io/fernando-mi-fotografia/premium.html');
  // Preserve status elements used by the original dashboard while removing disabled account actions.
  const hidden=document.createElement('div');hidden.hidden=true;
  for(const id of ['driveConnect','driveSync','driveDisconnect','driveStatus']){const el=document.createElement(id==='driveStatus'?'p':'button');el.id=id;el.textContent=id==='driveStatus'?'Drive disponible mediante la edición web':'';hidden.append(el);}
  panel.append(dh,dp,wb,hidden);localStorage.removeItem(driveAutoKey);
})();
