package il.simplebt;

import android.Manifest;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public final class Main extends Ui implements Radio.Listener {
    private static final String PERMISSION=Manifest.permission.ACCESS_COARSE_LOCATION;
    private Radio radio;
    private LinearLayout body;
    private ScrollView scroll;
    private boolean search, denied;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll=new ScrollView(this);
        body=layout(false);
        pad(body,14,10);
        body.setGravity(Gravity.TOP|Gravity.START);
        scroll.addView(body,new ScrollView.LayoutParams(FILL,WRAP));
        setContentView(scroll);
        radio=new Radio(this,this);
    }
    @Override public void onStart(){ super.onStart(); radio.resume(); }
    @Override public void onStop(){ radio.pause(); super.onStop(); }
    @Override public void onDestroy(){ radio.close(); super.onDestroy(); }
    @Override public void onBackPressed(){ if(search) select(false); else super.onBackPressed(); }
    private void select(boolean next) {
        if (search==next) return;
        search=next;
        scroll.scrollTo(0,0);
        if (!search) radio.stop();
        if (search && permitted() && radio.enabled() && radio.pending==null) radio.scan();
        else refresh();
    }
    private void open(Intent i) {
        try { startActivity(i); }
        catch (RuntimeException e) { message("ההגדרות אינן זמינות במכשיר זה"); }
    }
    private void settings(){open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));}
    public void message(String s){ Toast.makeText(this,s,Toast.LENGTH_SHORT).show(); }
    public void failed(String s){
        if(isFinishing()||isDestroyed()) return;
        new AlertDialog.Builder(this).setMessage(s)
            .setPositiveButton("הגדרות בלוטוס",(a,b)->settings()).setNegativeButton("סגירה",null).show();
    }
    public void paired(){
        search=false; scroll.scrollTo(0,0); message("המכשיר נשמר");
    }
    private boolean permitted(){ return checkSelfPermission(PERMISSION)==PackageManager.PERMISSION_GRANTED; }
    @Override public void onRequestPermissionsResult(int id,String[] p,int[] r){
        super.onRequestPermissionsResult(id,p,r);
        if(id!=10) return;
        denied=!permitted();
        if(!denied && search) radio.scan();
        refresh();
    }
    private void confirm(BluetoothDevice d) {
        AlertDialog dialog=new AlertDialog.Builder(this)
            .setTitle("למחוק את המכשיר?")
            .setMessage("\u2068"+radio.name(d)+"\u2069 יוסר מהמכשירים השמורים. כדי להתחבר שוב יהיה צורך בצימוד מחדש.")
            .setPositiveButton("מחיקה",(a,b)->radio.act(d,Radio.FORGET))
            .setNegativeButton("ביטול",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(RED);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
    private LinearLayout card(boolean connected){
        LinearLayout c=layout(false);
        pad(c,13,13);
        GradientDrawable back=bg(WHITE,18);
        if(connected){
            back.setColors(new int[]{0xff103261,0xff174992});
            back.setOrientation(GradientDrawable.Orientation.BL_TR);
        } else back.setStroke(dp(1),0xffdce5f2);
        c.setBackground(back);
        line(body,c,10);
        return c;
    }
    private int symbol(BluetoothDevice d){
        BluetoothClass type=d.getBluetoothClass();
        if(type==null || type.getMajorDeviceClass()!=BluetoothClass.Device.Major.AUDIO_VIDEO) return BT;
        switch(type.getDeviceClass()){
            case BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES:
            case BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET:
            case BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE: return HEADSET;
            default: return SOUND;
        }
    }
    private void device(BluetoothDevice d,boolean connected,boolean nearby) {
        LinearLayout c=card(connected);
        LinearLayout row=layout(true);
        ImageView icon=icon(symbol(d),connected?WHITE:BLUE,25);
        pad(icon,9,9);
        icon.setBackground(bg(connected?0x30ffffff:PALE,14));
        add(row,icon,44,44,0,0,0);
        LinearLayout info=layout(false);
        if(connected) {
            LinearLayout status=layout(true);
            View dot=new View(this); dot.setBackground(bg(MINT,9));
            add(status,dot,8,8,0,0,0);
            expand(status,text("מחובר כעת",13,MINT,true),6);
            line(info,status,0);
        }
        String name=radio.name(d);
        TextView title=text(name,connected?18:16,connected?WHITE:INK,true);
        title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        title.setMaxLines(3); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        line(info,title,0);
        expand(row,info,10); line(c,row,0);
        if(d.equals(radio.pending)){
            TextView t=text(radio.operation,14,connected?WHITE:BLUE,true);
            t.setMinHeight(dp(48)); t.setGravity(Gravity.CENTER); line(c,t,10);
            return;
        }
        LinearLayout actions=layout(true);
        String label=nearby?"צימוד":connected?"ניתוק":"חיבור";
        String action=nearby?Radio.PAIR:connected?Radio.DROP:Radio.CONNECT;
        View primary=button(label,0,connected?INK:WHITE,connected?WHITE:BLUE,()->radio.act(d,action));
        primary.setContentDescription(label+" "+name);
        expand(actions,primary,0);
        if(!nearby && d.getBondState()==BluetoothDevice.BOND_BONDED) {
            View remove=button("מחיקה",TRASH,connected?WHITE:RED,connected?0x25ffffff:LIGHT,()->confirm(d));
            remove.setContentDescription("מחיקה של "+name);
            expand(actions,remove,9);
            remove.setEnabled(radio.pending==null);
        }
        primary.setEnabled(radio.pending==null);
        if(radio.pending!=null) actions.setAlpha(0.5f);
        line(c,actions,11);
    }
    private View tab(String title,int icon,boolean isSearch){
        boolean on=isSearch==search;
        View t=button(title,icon,on?BLUE:MUTED,on?WHITE:0,()->select(isSearch));
        t.setSelected(on);
        if(on) t.setElevation(dp(2));
        return t;
    }
    @Override public void refresh(){
        body.removeAllViews();
        LinearLayout header=layout(true);
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        add(header,logo,36,36,0,0,0);
        expand(header,text("בלוטוס",21,INK,true),9);
        View settings=button("",SETTINGS,INK,WHITE,this::settings);
        settings.setContentDescription("הגדרות בלוטוס");
        add(header,settings,48,48,0,0,0);
        line(body,header,0);
        if(!radio.enabled()){
            LinearLayout c=card(true);
            line(c,text(radio.supported()?"הבלוטוס כבוי":"בלוטוס אינו זמין",17,WHITE,true),0);
            if(radio.supported()) line(c,button("הפעלת בלוטוס",BT,BLUE,WHITE,()->open(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))),12);
            return;
        }
        if(radio.active.isEmpty()){
            LinearLayout c=card(true);
            line(c,text("הבלוטוס פעיל",13,MINT,true),0);
            line(c,text("אין מכשיר מחובר",17,WHITE,true),3);
        } else for(BluetoothDevice d:radio.active) device(d,true,false);
        LinearLayout tabs=layout(true);
        tabs.setBackground(bg(0xffe0e8f5,15)); pad(tabs,4,4);
        expand(tabs,tab("שמורים",SAVED,false),0);
        expand(tabs,tab("חיפוש",SEARCH,true),4);
        line(body,tabs,14);
        if(search) searchPanel();
        else {
            for(BluetoothDevice d:radio.saved) device(d,false,false);
            if(radio.saved.isEmpty()){
                LinearLayout c=card(false);
                line(c,text(radio.active.isEmpty()?"אין מכשירים שמורים":"אין מכשירים שמורים נוספים",14,MUTED,false),0);
                line(c,button("חיפוש מכשיר חדש",SEARCH,BLUE,PALE,()->select(true)),10);
            }
        }
    }
    private void searchPanel(){
        LinearLayout c=card(false);
        if(!permitted()){
            boolean blocked=denied&&!shouldShowRequestPermissionRationale(PERMISSION);
            line(c,text("חיפוש מכשירים חדשים",15,INK,true),0);
            line(c,text("כדי למצוא מכשירים קרובים, אנדרואיד מבקש הרשאת מיקום. האפליקציה לא שומרת מיקום.",13,MUTED,false),6);
            line(c,button(blocked?"פתיחת הרשאות":"אישור וחיפוש",SEARCH,WHITE,BLUE,()->{
                if(blocked) open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
                else requestPermissions(new String[]{PERMISSION},10);
            }),12);
            return;
        }
        if(radio.pending!=null){
            line(c,text(radio.operation,15,BLUE,true),0);
        } else if(radio.scanning){
            LinearLayout r=layout(true);
            add(r,new ProgressBar(this),26,26,0,0,0);
            expand(r,text("מחפש מכשירים…",15,INK,true),9);
            line(c,r,0);
            line(c,button("עצירת חיפוש",0,BLUE,PALE,()->{radio.stop();refresh();}),10);
        } else {
            if(radio.searched && radio.found.isEmpty()) line(c,text("לא נמצאו מכשירים חדשים",14,INK,true),0);
            line(c,button(radio.searched?"חיפוש חוזר":"התחלת חיפוש",SEARCH,WHITE,BLUE,radio::scan),radio.searched?8:0);
        }
        if(radio.found.isEmpty() && radio.pending==null) {
            line(c,text("ודאו שהמכשיר החדש מופעל ונמצא במצב צימוד.",13,MUTED,false),10);
            LocationManager m=getSystemService(LocationManager.class);
            if(!radio.scanning && radio.searched && m!=null && !m.isLocationEnabled()){
                line(c,text("אם המכשיר לא נמצא, נסו להפעיל את המיקום ולחפש שוב.",13,MUTED,false),8);
                line(c,button("הגדרות מיקום",0,BLUE,PALE,()->open(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))),8);
            }
        }
        for(BluetoothDevice d:radio.found) device(d,false,true);
    }
}
