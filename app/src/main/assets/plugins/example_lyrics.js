var plugin = {
  id:'example.lyrics',name:'示例歌词（需自行配置 API）',version:'1.0.0',author:'AndyPlayer',type:'lyrics',
  getLyric:function(song){
    // 在日志页可查看访问失败；默认占位地址没有实际歌词数据。
    var endpoint=storage.get('endpoint') || 'https://example.com/api/lyrics';
    try {
      var response=http.get(endpoint+'?title='+encodeURIComponent(song.title)+'&artist='+encodeURIComponent(song.artist));
      if(response.status!==200){console.warn('歌词接口状态',response.status);return null;}
      var data=JSON.parse(response.body);return typeof data.lrc==='string'?data.lrc:null;
    } catch(error){console.warn('示例歌词不可用',String(error));return null;}
  }
};
