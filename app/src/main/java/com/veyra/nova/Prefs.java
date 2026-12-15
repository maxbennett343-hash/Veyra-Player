package com.veyra.nova;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/** Local-only state: no network permissions, analytics or advertising SDKs. */
public final class Prefs {
    public static final String[] AUDIO={"MP3","M4A","AAC","FLAC","WAV","OGG","OPUS","WMA","AMR","MID","AIFF","APE","MP2","AC3"};
    public static final String[] VIDEO={"MP4","MKV","WEBM","MOV","AVI","M4V","3GP","TS","MPEG","WMV","FLV","M2TS"};
    public static final String[] COLORS={"Океан","Лаванда","Роза","Мята","Янтарь","Алый","Индиго","Лёд"};
    private final SharedPreferences sp;
    public Prefs(Context c){sp=c.getSharedPreferences("veyra_nova_settings",Context.MODE_PRIVATE);}
    public boolean bool(String key,boolean def){return sp.getBoolean(key,def);}
    public void flag(String key,boolean value){sp.edit().putBoolean(key,value).apply();}
    public int number(String key,int def){return sp.getInt(key,def);}
    public void putNumber(String key,int n){sp.edit().putInt(key,n).apply();}
    public String string(String key,String def){return sp.getString(key,def);}
    public void putString(String key,String value){sp.edit().putString(key,value).apply();}
    /** Each file retains its own bookmark; the last-item pointer is saved atomically with it. */
    public int audioPosition(String id){return number("audio_resume_"+id,
        id.equals(string("last_audio_id",""))?number("last_audio_pos",0):0);}
    public void saveAudio(String id,String title,String artist,long pos){
        int value=(int)Math.max(0,Math.min(Integer.MAX_VALUE,pos));
        sp.edit().putInt("audio_resume_"+id,value).putString("last_audio_id",id)
            .putInt("last_audio_pos",value).putString("last_audio_title",title)
            .putString("last_audio_artist",artist).apply();
    }
    public int accent(){return Math.max(0,Math.min(COLORS.length-1,number("accent",0)));}
    /** 0 night; 1 light; 2 AMOLED black. Existing dark preference is migrated lazily. */
    public int themeMode(){return number("theme_mode",bool("dark",true)?0:1);}
    public boolean dark(){return themeMode()!=1;}
    public boolean animation(){return bool("animations",true);}
    public boolean audio(){return bool("audio",true);}
    public int soundQuality(){return Math.max(0,Math.min(3,number("sound_quality",2)));}
    public boolean video(){return bool("video",true);}
    public int minSeconds(){return number("minimum",15);}
    public boolean showAllSounds(){return bool("all_sounds",false);}
    public boolean format(String ext){return bool("format_"+ext,!"OTHER".equals(ext));}
    public void setAllFormats(boolean state){SharedPreferences.Editor e=sp.edit();for(String ext:AUDIO)e.putBoolean("format_"+ext,state);for(String ext:VIDEO)e.putBoolean("format_"+ext,state);e.putBoolean("format_OTHER",state).apply();}
    public boolean accepted(MediaItem m){
        if(m.video)return video()&&format(m.extension)&&!hidden(m);
        if(!audio()||!format(m.extension)||hidden(m))return false;
        if(showAllSounds())return true;
        String path=m.folder.toLowerCase(Locale.ROOT);
        if(!m.music || path.contains("ringtones/") || path.contains("notifications/") || path.contains("alarms/"))return false;
        return m.durationMs==0 || m.durationMs>=minSeconds()*1000L;
    }
    private Set<String> getSet(String key){return new HashSet<>(sp.getStringSet(key,Collections.emptySet()));}
    private boolean in(String key,String id){return getSet(key).contains(id);}
    private void flip(String key,String id){Set<String> s=getSet(key);if(!s.add(id))s.remove(id);sp.edit().putStringSet(key,s).apply();}
    public boolean favorite(MediaItem m){return in("favorites",m.id());}
    public void favoriteToggle(MediaItem m){flip("favorites",m.id());}
    public boolean hidden(MediaItem m){return in("hidden",m.id());}
    public void hide(MediaItem m){if(!hidden(m))flip("hidden",m.id());}
    public void resetHidden(){sp.edit().remove("hidden").apply();}
    public int hiddenCount(){return getSet("hidden").size();}
    public void removeReferences(MediaItem m){for(String key:new String[]{"hidden","favorites"}){Set<String> s=getSet(key);if(s.remove(m.id()))sp.edit().putStringSet(key,s).apply();}removeFromCollections(m);}
    public List<String> playlistNames(){
        LinkedHashSet<String> names=new LinkedHashSet<>();
        try{JSONObject obj=new JSONObject(string("playlists","{}"));JSONArray arr=obj.names();if(arr!=null)for(int i=0;i<arr.length();i++)names.add(arr.optString(i));}catch(Exception ignored){}
        return new ArrayList<>(names);
    }
    public Set<String> playlistItems(String name){
        HashSet<String> set=new HashSet<>();
        try{JSONArray arr=new JSONObject(string("playlists","{}")).optJSONArray(name);if(arr!=null)for(int i=0;i<arr.length();i++)set.add(arr.optString(i));}catch(Exception ignored){}
        return set;
    }
    public void createPlaylist(String name){name=name.trim();if(name.isEmpty())return;
        try{JSONObject obj=new JSONObject(string("playlists","{}"));if(!obj.has(name))obj.put(name,new JSONArray());putString("playlists",obj.toString());}catch(Exception ignored){}
    }
    public void deletePlaylist(String name){try{JSONObject obj=new JSONObject(string("playlists","{}"));obj.remove(name);putString("playlists",obj.toString());}catch(Exception ignored){}}
    public void addToPlaylist(String name,MediaItem m){try{JSONObject obj=new JSONObject(string("playlists","{}"));Set<String> ids=playlistItems(name);ids.add(m.id());obj.put(name,new JSONArray(ids));putString("playlists",obj.toString());}catch(Exception ignored){}}
    public void removeFromPlaylist(String name,MediaItem m){try{JSONObject obj=new JSONObject(string("playlists","{}"));Set<String> ids=playlistItems(name);ids.remove(m.id());obj.put(name,new JSONArray(ids));putString("playlists",obj.toString());}catch(Exception ignored){}}
    private void removeFromCollections(MediaItem m){for(String n:playlistNames())removeFromPlaylist(n,m);}
}
