/* Local streaming reader for the PortfolioKF version 2 backup. No network. */
(function(root){
  class Reader {
    constructor(file){this.file=file;this.offset=0;this.buf='';this.pos=0;this.decoder=new TextDecoder('utf-8',{fatal:true});}
    async fill(){
      if(this.pos<this.buf.length)return true;
      if(this.offset>=this.file.size)return false;
      const end=Math.min(this.offset+1024*1024,this.file.size);
      this.buf=this.decoder.decode(await this.file.slice(this.offset,end).arrayBuffer(),{stream:end<this.file.size});
      this.offset=end;this.pos=0;
      return this.buf.length>0 || this.fill();
    }
    async peek(){while(await this.fill()){let c=this.buf[this.pos];if(!/\s/.test(c))return c;this.pos++;}return '';}
    async expect(c){if(await this.peek()!==c)throw Error('Formato JSON inesperado: falta '+c);this.pos++;}
    async value(){
      let first=await this.peek();if(!first)throw Error('Fin inesperado de copia');
      let compound=first==='{'||first==='[', quoted=first==='"';
      let depth=0,inside=false,escape=false,started=false,parts=[];
      while(await this.fill()){
        let start=this.pos;
        for(;this.pos<this.buf.length;this.pos++){
          const ch=this.buf[this.pos];
          if(!compound&&!quoted){
            if(/[\s,\]}]/.test(ch)){parts.push(this.buf.slice(start,this.pos));return JSON.parse(parts.join(''));}
            continue;
          }
          if(inside){
            if(escape)escape=false;
            else if(ch==='\\')escape=true;
            else if(ch==='"'){inside=false;if(quoted){this.pos++;parts.push(this.buf.slice(start,this.pos));return JSON.parse(parts.join(''));}}
          }else if(ch==='"'){inside=true;}
          else if(ch==='{'||ch==='['){depth++;started=true;}
          else if(ch==='}'||ch===']'){
            depth--;if(compound&&started&&depth===0){this.pos++;parts.push(this.buf.slice(start,this.pos));return JSON.parse(parts.join(''));}
          }
        }
        parts.push(this.buf.slice(start,this.pos));
      }
      if(!compound&&!quoted)return JSON.parse(parts.join(''));
      throw Error('Copia incompleta');
    }
  }
  async function scanBackup(file, callbacks={}){
    const r=new Reader(file),first=await r.peek(),ids=new Set();let version=1,seen=false,count=0,coverSeen=false;
    const validData=x=>typeof x==='string'&&/^data:image\/[a-z0-9.+-]+;base64,/i.test(x)&&x.length>x.indexOf(',')+1;
    async function photos(){
      if(seen)throw Error('Lista de fotos repetida');seen=true;await r.expect('[');
      if(await r.peek()===']'){r.pos++;return;}
      while(true){
        const x=await r.value();
        if(!x||typeof x!=='object'||typeof x.id!=='string'||!x.id||x.id==='__cover__'||ids.has(x.id)||typeof x.cat!=='string'||!x.cat||typeof x.name!=='string'||!validData(x.data)||x.trashedAt)throw Error('Ficha incompatible en fotografía '+(count+1));
        ids.add(x.id);count++;if(callbacks.photo)await callbacks.photo(x,count);
        const sep=await r.peek();if(sep===']'){r.pos++;break;}await r.expect(',');
      }
    }
    if(first==='[')await photos();
    else{
      await r.expect('{');
      if(await r.peek()!=='}')while(true){
        const key=await r.value();if(typeof key!=='string')throw Error('Campo JSON inválido');await r.expect(':');
        if(key==='photos')await photos();
        else if(key==='cover'){if(coverSeen)throw Error('Portada repetida');coverSeen=true;const c=await r.value();if(typeof c!=='string'||(c&&!validData(c)))throw Error('Portada incompatible');if(callbacks.cover)await callbacks.cover(c);}
        else if(key==='version')version=await r.value();
        else await r.value();
        if(await r.peek()==='}')break;await r.expect(',');
      }
      await r.expect('}');
    }
    if(!seen||![1,2].includes(version)||await r.peek())throw Error('Formato de copia no compatible');
    return {count,version,coverSeen};
  }
  root.scanPortfolioBackup=scanBackup;
})(globalThis);
