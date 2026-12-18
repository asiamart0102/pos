package android.database;
import java.sql.*;
public class Cursor implements AutoCloseable {
    public static final int FIELD_TYPE_INTEGER=1;
    final ResultSet r;
    public Cursor(ResultSet result){r=result;}
    public boolean moveToFirst(){return moveToNext();}
    public boolean moveToNext(){try{return r.next();}catch(Exception e){throw new RuntimeException(e);}}
    public long getLong(int i){try{return r.getLong(i+1);}catch(Exception e){throw new RuntimeException(e);}}
    public String getString(int i){try{return r.getString(i+1);}catch(Exception e){throw new RuntimeException(e);}}
    public int getType(int i){try{return r.getObject(i+1) instanceof Number?1:0;}catch(Exception e){throw new RuntimeException(e);}}
    public String[] getColumnNames(){
        try{
            ResultSetMetaData m=r.getMetaData();String[] names=new String[m.getColumnCount()];
            for(int i=0;i<names.length;i++)names[i]=m.getColumnLabel(i+1);
            return names;
        }catch(Exception e){throw new RuntimeException(e);}
    }
    public void close(){try{r.getStatement().close();}catch(Exception e){throw new RuntimeException(e);}}
}
