package il.simplebt;

import android.bluetooth.*;
import android.content.*;
import android.os.Handler;
import android.os.ParcelUuid;
import android.util.Log;
import java.util.*;

final class Radio extends BroadcastReceiver implements BluetoothProfile.ServiceListener {
    interface Listener {
        void refresh();
        void failed(String message);
        void paired();
        void message(String message);
    }
    static final String CONNECT = "מתחבר…", DROP = "מתנתק…", FORGET = "מוחק…", PAIR = "מבצע צימוד…";
    private static final int HID_HOST = 4;
    private final Context ctx;
    private final Listener listener;
    private final BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
    private final Handler timer = new Handler();
    private final Map<Integer,BluetoothProfile> profiles = new HashMap<>();
    final Set<BluetoothDevice> active = new LinkedHashSet<>();
    final List<BluetoothDevice> saved = new ArrayList<>();
    final Set<BluetoothDevice> found = new LinkedHashSet<>();
    private final Set<BluetoothDevice> links = new HashSet<>();
    private final Map<BluetoothDevice,String> names = new HashMap<>();
    BluetoothDevice pending;
    String operation;
    boolean scanning, searched, closed;
    private boolean visible;
    private final Runnable update = this::refresh;
    private final Runnable timeout = () -> {
        refresh();
        if (pending != null) fail(PAIR.equals(operation) ? "הצימוד לא הושלם. ודאו שהמכשיר במצב צימוד." :
            "הפעולה לא הושלמה. בדקו שהמכשיר פועל ונמצא בקרבת מקום.");
    };
    private final Runnable scanTimeout = () -> { stop(); refresh(); };

    Radio(Context c, Listener l) {
        ctx=c;
        listener=l;
        if (adapter==null) return;
        IntentFilter f = new IntentFilter();
        for (String s : new String[]{BluetoothAdapter.ACTION_STATE_CHANGED,
                BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED, BluetoothAdapter.ACTION_DISCOVERY_FINISHED,
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothDevice.ACTION_FOUND, BluetoothDevice.ACTION_NAME_CHANGED,
                BluetoothDevice.ACTION_BOND_STATE_CHANGED, BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                "android.bluetooth.input.profile.action.CONNECTION_STATE_CHANGED"}) f.addAction(s);
        ctx.registerReceiver(this,f);
        for (int id : new int[]{BluetoothProfile.A2DP,BluetoothProfile.HEADSET,HID_HOST}) {
            try { adapter.getProfileProxy(ctx,this,id); } catch (RuntimeException ignored) {}
        }
        Log.i("SimpleBT","Forget API available: "+available(BluetoothDevice.class,"removeBond"));
    }
    boolean supported() { return adapter!=null; }
    boolean enabled() { return supported() && adapter.isEnabled(); }
    public void onServiceConnected(int id,BluetoothProfile p) {
        if (closed) { adapter.closeProfileProxy(id,p); return; }
        profiles.put(id,p);
        Log.i("SimpleBT","Profile "+id+" connect/disconnect available: "+
            available(p.getClass(),"connect",BluetoothDevice.class)+"/"+
            available(p.getClass(),"disconnect",BluetoothDevice.class));
        later();
    }
    public void onServiceDisconnected(int id) { profiles.remove(id); later(); }
    private static boolean available(Class<?> c,String name,Class<?>... args) {
        try { c.getMethod(name,args); return true; }
        catch (ReflectiveOperationException | RuntimeException e) { return false; }
    }
    void resume() { visible=true; refresh(); }
    void pause() { visible=false; stop(); }
    void close() {
        closed=true;
        stop();
        timer.removeCallbacksAndMessages(null);
        if (supported()) ctx.unregisterReceiver(this);
        for (Map.Entry<Integer,BluetoothProfile> e : profiles.entrySet())
            adapter.closeProfileProxy(e.getKey(),e.getValue());
    }
    String name(BluetoothDevice d) {
        String s=d.getName();
        if (s==null || s.trim().isEmpty()) s=names.get(d);
        if (s==null || s.trim().isEmpty()) return d.getAddress();
        return s.replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
    }
    private void later() {
        if (closed) return;
        timer.removeCallbacks(update);
        timer.postDelayed(update,150);
    }
    private boolean linkUp(BluetoothDevice d) {
        try { return Boolean.TRUE.equals(BluetoothDevice.class.getMethod("isConnected").invoke(d)); }
        catch (ReflectiveOperationException | RuntimeException e) { return links.contains(d); }
    }
    private void refresh() {
        if (closed) return;
        active.clear();
        saved.clear();
        if (enabled()) {
            for (BluetoothProfile p : profiles.values()) {
                try { active.addAll(p.getConnectedDevices()); } catch (RuntimeException ignored) {}
            }
            Set<BluetoothDevice> bonds=adapter.getBondedDevices();
            if (bonds!=null) {
                for (BluetoothDevice d:bonds) {
                    if (linkUp(d)) active.add(d);
                    if (!active.contains(d)) saved.add(d);
                }
                found.removeAll(bonds);
            }
            found.removeAll(active);
            saved.sort(Comparator.comparing(this::name,String.CASE_INSENSITIVE_ORDER));
            if (pending!=null) {
                boolean connected=active.contains(pending);
                boolean bonded=pending.getBondState()==BluetoothDevice.BOND_BONDED;
                if (PAIR.equals(operation) && bonded) {
                    reset();
                    listener.paired();
                } else if ((CONNECT.equals(operation) && connected && profileReady(pending)) ||
                        (DROP.equals(operation) && !connected) ||
                        (FORGET.equals(operation) && pending.getBondState()==BluetoothDevice.BOND_NONE)) {
                    reset();
                }
            }
        } else {
            reset(); scanning=false; searched=false; found.clear(); links.clear();
        }
        if (visible) listener.refresh();
    }
    private boolean profileReady(BluetoothDevice d) {
        for (BluetoothProfile p:profiles.values())
            if (p.getConnectionState(d)==BluetoothProfile.STATE_CONNECTED) return true;
        return false;
    }
    @Override public void onReceive(Context c,Intent i) {
        String action=i.getAction();
        BluetoothDevice d=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
            if (!scanning || adapter.isDiscovering()) return;
            scanning=false;
            timer.removeCallbacks(scanTimeout);
        } else if (BluetoothDevice.ACTION_FOUND.equals(action)) {
            if (!scanning || d==null || d.getBondState()!=BluetoothDevice.BOND_NONE || active.contains(d)) return;
            String s=i.getStringExtra(BluetoothDevice.EXTRA_NAME);
            if (s!=null) names.put(d,s);
            if (!found.add(d) && s==null) return;
        } else if (d!=null) {
            if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) links.add(d);
            if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)) links.remove(d);
            if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action) && d.equals(pending)
                    && PAIR.equals(operation) && d.getBondState()==BluetoothDevice.BOND_NONE) {
                reset();
                listener.message("הצימוד בוטל או נכשל");
            }
        }
        later();
    }

    void scan() {
        if (!enabled() || scanning || pending!=null) return;
        found.clear();
        searched=true;
        try { scanning=adapter.startDiscovery(); }
        catch (RuntimeException e) { scanning=false; }
        if (scanning) timer.postDelayed(scanTimeout,30000);
        else { searched=false; listener.failed("לא ניתן להתחיל בחיפוש. בדקו את הגדרות הבלוטוס."); }
        refresh();
    }
    void stop() {
        timer.removeCallbacks(scanTimeout);
        if (scanning && enabled()) adapter.cancelDiscovery();
        scanning=false;
    }
    private void reset() {
        pending=null; operation=null;
        timer.removeCallbacks(timeout);
    }
    private void fail(String reason) {
        reset();
        refresh();
        if (visible) listener.failed(reason);
    }
    // Android 9 exposes profile control on some builds only. Never change global policy.
    private boolean control(BluetoothDevice d,boolean connect) {
        Set<Integer> services=new HashSet<>();
        ParcelUuid[] uuids=d.getUuids();
        if (uuids!=null) for (ParcelUuid u:uuids) {
            int service=(int)(u.getUuid().getMostSignificantBits()>>>32);
            if (service==0x110b) services.add(BluetoothProfile.A2DP);
            if (service==0x1108 || service==0x111e) services.add(BluetoothProfile.HEADSET);
            if (service==0x1124 || service==0x1812) services.add(HID_HOST);
        }
        boolean sent=false;
        for (Map.Entry<Integer,BluetoothProfile> entry:profiles.entrySet()) {
            int id=entry.getKey();
            BluetoothProfile p=entry.getValue();
            if (connect && (services.isEmpty()?id==HID_HOST:!services.contains(id))) continue;
            if (!connect && p.getConnectionState(d)==BluetoothProfile.STATE_DISCONNECTED) continue;
            try {
                Object result=p.getClass().getMethod(connect?"connect":"disconnect",BluetoothDevice.class).invoke(p,d);
                if (Boolean.TRUE.equals(result)) sent=true;
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
        return sent;
    }
    void act(BluetoothDevice d,String action) {
        if (!enabled() || pending!=null) return;
        stop();
        pending=d; operation=action;
        boolean sent=false;
        try {
            if (PAIR.equals(action)) sent=d.createBond();
            else if (FORGET.equals(action))
                sent=Boolean.TRUE.equals(BluetoothDevice.class.getMethod("removeBond").invoke(d));
            else sent=control(d,CONNECT.equals(action));
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        if (!sent) {
            fail("לא ניתן לבצע את הפעולה ישירות. אפשר להמשיך בהגדרות הבלוטוס.");
            return;
        }
        timer.postDelayed(timeout,PAIR.equals(action)?60000:16000);
        refresh();
        timer.postDelayed(this::refresh,1400);
    }
}
