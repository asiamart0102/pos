package android.content;
import android.database.sqlite.SQLiteDatabase;
public class Context {
    private final SharedPreferences preferences=new SharedPreferences();
    public SharedPreferences getSharedPreferences(String name,int mode){return preferences;}
    public SQLiteDatabase openOrCreateDatabase(String name,int mode,Object factory){return new SQLiteDatabase();}
}
