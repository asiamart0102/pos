package android.database.sqlite;
import java.sql.*;
import android.database.Cursor;
public class SQLiteDatabase {
    Connection c;boolean success;
    public SQLiteDatabase(){try{c=DriverManager.getConnection("jdbc:sqlite::memory:");}catch(Exception e){throw new RuntimeException(e);}}
    public void setForeignKeyConstraintsEnabled(boolean enable){execSQL("PRAGMA foreign_keys=ON");}
    public void disableWriteAheadLogging(){execSQL("PRAGMA journal_mode=DELETE");}
    PreparedStatement bind(String sql,Object[] args)throws Exception{
        PreparedStatement p=c.prepareStatement(sql);
        for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);
        return p;
    }
    public void execSQL(String sql,Object... args){
        try(PreparedStatement p=bind(sql,args)){p.execute();}catch(Exception e){throw new RuntimeException(e);}
    }
    public Cursor rawQuery(String sql,String[] args){
        try{return new Cursor(bind(sql,args).executeQuery());}catch(Exception e){throw new RuntimeException(e);}
    }
    public void beginTransaction(){success=false;execSQL("BEGIN");}
    public void setTransactionSuccessful(){success=true;}
    public void endTransaction(){execSQL(success?"COMMIT":"ROLLBACK");}
}
