(function() {
  'use strict';
  if (window.__citrusHookInstalled) return;
  Object.defineProperty(window, '__citrusHookInstalled', {value:true});
  try { window.__citrusCapture=sessionStorage.getItem('__citrusCapture')==='yes'; } catch(e) { window.__citrusCapture=false; }
  var sequence=0;
  function redact(s) {
    if (typeof s!=='string') { try{s=String(s)}catch(e){return '[unavailable]'} }
    s=s.slice(0,11000);
    return s
      .replace(/("(?:authorization|cookie|set-cookie|password|passwd|access_token|refresh_token|id_token|session|client_secret|api_key|credential|token|auth|secret)"\s*:\s*")[^"]*/ig,'$1[redacted]')
      .replace(/((?:token|auth|secret|password|session|api_key)=)[^&\s]+/ig,'$1[redacted]')
      .replace(/((?:authorization|cookie|set-cookie)\s*:\s*)[^\r\n]+/ig,'$1[redacted]');
  }
  function safeHeaders(raw) {
    try {
      var h=new Headers(raw), lines=[];
      h.forEach(function(value,key) {
        lines.push(key+': '+(/authorization|cookie|token|secret|credential|password|api.key/i.test(key)?'[redacted]':redact(value)));
      });
      return lines.join('\n');
    }catch(err){return '(headers unavailable)'}
  }
  function preview(value) {
    try {
      if(value==null)return '';
      if(typeof value==='string')return redact(value);
      if(value instanceof URLSearchParams)return redact(String(value));
      if(typeof FormData!=='undefined' && value instanceof FormData)return '[multipart form data - not recorded]';
      if(typeof Blob!=='undefined' && value instanceof Blob)return '[Blob '+value.size+' bytes - not recorded]';
      return '[binary or streaming request body not recorded]';
    }catch(e){return '[request body unavailable]'}
  }
  function report(data) {
    try {
      data.kind='network';
      if(typeof CitrusBridge!=='undefined' && CitrusBridge.postMessage)
        CitrusBridge.postMessage(JSON.stringify(data).slice(0,35500));
    } catch(e){}
  }
  if (typeof window.fetch==='function') {
    var originalFetch=window.fetch;
    window.fetch=function(input,init){
      var id=++sequence, started=performance.now(), url='',method='GET',headers='',body='';
      try {
        url=typeof input==='string'?input:input&&input.url?input.url:String(input);
        method=(init&&init.method)||(input&&input.method)||'GET';
        headers=safeHeaders((init&&init.headers)||(input&&input.headers));
        body=window.__citrusCapture&&init&&init.body?preview(init.body):'';
      }catch(e){}
      report({id:id,type:'fetch',method:String(method).toUpperCase(),url:String(url),requestHeaders:headers,
        requestBody:body});
      var promise;
      try { promise=originalFetch.apply(this,arguments) }
      catch(e){report({id:id,type:'fetch',status:0,elapsed:Math.round(performance.now()-started),error:String(e)});throw e}
      return Promise.resolve(promise).then(function(response){
        var meta={id:id,type:'fetch',status:response.status,elapsed:Math.round(performance.now()-started),
          responseHeaders:safeHeaders(response.headers)};
        var type=response.headers&&response.headers.get('content-type')||'';
        if (window.__citrusCapture && /(?:text\/|json|javascript|xml|graphql|x-www-form-urlencoded)/i.test(type)) {
          try {
            response.clone().text().then(function(t){meta.responseBody=redact(t);report(meta)},function(){report(meta)})
          }catch(e){report(meta)}
        } else report(meta);
        return response;
      },function(error){
        report({id:id,type:'fetch',status:0,elapsed:Math.round(performance.now()-started),error:String(error)});
        throw error;
      });
    };
  }
  if(typeof XMLHttpRequest!=='undefined'){
    var open=XMLHttpRequest.prototype.open,send=XMLHttpRequest.prototype.send,
      set=XMLHttpRequest.prototype.setRequestHeader;
    XMLHttpRequest.prototype.open=function(method,url){
      try {this.__citrus={id:++sequence,started:0,method:String(method).toUpperCase(),
          url:String(url),headers:[]}} catch(e){}
      return open.apply(this,arguments);
    };
    XMLHttpRequest.prototype.setRequestHeader=function(name,value){
      try {if(this.__citrus)this.__citrus.headers.push(name+': '+(/authorization|cookie|token|secret|password/i.test(name)?'[redacted]':redact(String(value))))}catch(e){}
      return set.apply(this,arguments);
    };
    XMLHttpRequest.prototype.send=function(body){
      var self=this,m=this.__citrus;
      if(m){
        m.started=performance.now();
        report({id:m.id,type:'xhr',method:m.method,url:m.url,requestHeaders:m.headers.join('\n'),
          requestBody:window.__citrusCapture?preview(body):''});
        this.addEventListener('loadend',function(){
          var out={id:m.id,type:'xhr',elapsed:Math.round(performance.now()-m.started)};
          try {out.status=self.status;out.responseHeaders=redact(self.getAllResponseHeaders())}catch(e){}
          if(window.__citrusCapture){
            try{
              var ct=self.getResponseHeader('content-type')||'';
              if((self.responseType===''||self.responseType==='text') &&
                 /(?:text\/|json|javascript|xml|graphql|x-www-form-urlencoded)/i.test(ct))
                out.responseBody=redact(self.responseText);
            }catch(e){}
          }
          report(out);
        },{once:true});
      }
      return send.apply(this,arguments);
    };
  }
})();