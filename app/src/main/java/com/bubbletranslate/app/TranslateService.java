package com.bubbletranslate.app;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import com.google.mlkit.nl.languageid.*;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.common.model.DownloadConditions;
import java.util.*;

public class TranslateService extends AccessibilityService {
  private final Handler main=new Handler(Looper.getMainLooper());
  private final Map<String,String> cache=new LinkedHashMap<String,String>(64,.75f,true){protected boolean removeEldestEntry(Map.Entry<String,String> e){return size()>300;}};
  private final Set<String> pending=new HashSet<>();
  private final Map<String,Long> failed=new HashMap<>();
  private final Map<String,Translator> translators=new HashMap<>();
  private LanguageIdentifier identifier;
  private WindowManager wm;
  private TextView bubble;
  private WindowManager.LayoutParams bubbleParams;
  private Layer layer;
  private boolean active=false, inWa=false, stopped=false;
  private String currentTarget="he";
  private final Runnable refresh=this::scan;
  private final Runnable repaint=this::scan;
  private final Runnable pulse=new Runnable(){public void run(){if(stopped)return;scan();main.postDelayed(this,1000);}};
  private static class Msg {final Rect bounds;final String text; Msg(Rect b,String t){bounds=b;text=t;}}
  private static class Item {final Rect bounds;final String text;Item(Rect b,String t){bounds=b;text=t;}}
  int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
  boolean whatsapp(CharSequence p){return p!=null&&(p.toString().equals("com.whatsapp")||p.toString().equals("com.whatsapp.w4b"));}
  @Override protected void onServiceConnected(){super.onServiceConnected();stopped=false;wm=(WindowManager)getSystemService(WINDOW_SERVICE);identifier=LanguageIdentification.getClient();main.removeCallbacks(pulse);main.post(pulse);}
  @Override public void onAccessibilityEvent(AccessibilityEvent e){
    if(stopped||wm==null)return;
    CharSequence pkg=e.getPackageName();
    if(pkg!=null && pkg.toString().equals(getPackageName()))return;
    if(!inWa&&!whatsapp(pkg)&&e.getEventType()!=AccessibilityEvent.TYPE_WINDOWS_CHANGED)return;
    if(layer!=null)layer.setItems(Collections.emptyList());
    main.removeCallbacks(refresh);main.postDelayed(refresh,180);
  }
  private void scan(){
    if(stopped||wm==null)return;
    AccessibilityNodeInfo root=getRootInActiveWindow();
    try {
      inWa=root!=null&&whatsapp(root.getPackageName());
      if(!inWa){hide();active=false;return;}
      showBubble();
      if(!active)return;
      String target=getSharedPreferences("settings",MODE_PRIVATE).getString("target","he");currentTarget=target;
      ArrayList<Msg> messages=new ArrayList<>();
      walk(root,messages,0);
      ArrayList<Item> items=new ArrayList<>();
      for(Msg m:messages){String key=target+"\n"+m.text;String val=cache.get(key);
        if(val!=null&&!val.equals(m.text))items.add(new Item(m.bounds,val));
        else if(val==null&&!pending.contains(key)&&pending.size()<24&&SystemClock.elapsedRealtime()>=failed.getOrDefault(key,0L))translate(key,m.text,target);
      }
      showLayer();if(layer!=null)layer.setItems(items);
      updateBubble();
    }catch(Exception e){if(layer!=null)layer.setItems(Collections.emptyList());}
    finally{if(root!=null)root.recycle();}
  }
  private void walk(AccessibilityNodeInfo n,List<Msg> out,int depth){
    if(n==null||depth>45||out.size()>=50||!n.isVisibleToUser()||n.isPassword())return;
    String id=n.getViewIdResourceName();
    CharSequence text=n.getText();
    if(id!=null&&text!=null&&!n.isEditable()&&(id.endsWith(":id/message_text")||id.endsWith(":id/conversation_text")||id.endsWith(":id/quoted_message_text")||id.endsWith(":id/caption"))){
      String s=text.toString().trim();Rect r=new Rect();n.getBoundsInScreen(r);
      if(s.length()>=2&&s.length()<=2000&&r.width()>dp(12)&&r.height()>dp(8)&&s.codePoints().anyMatch(Character::isLetter)){
        boolean duplicate=false;for(Msg m:out)if(m.bounds.equals(r)&&m.text.equals(s)){duplicate=true;break;}
        if(!duplicate)out.add(new Msg(r,s));return;
      }
    }
    for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo child=n.getChild(i);if(child!=null){try{walk(child,out,depth+1);}finally{child.recycle();}}}
  }
  private void translate(String key,String text,String target){
    pending.add(key);
    identifier.identifyLanguage(text).addOnSuccessListener(tag->{
      if(stopped)return;
      String src=TranslateLanguage.fromLanguageTag(tag);
      if(src==null||src.equals(target)){finish(key,text);return;}
      String pair=src+"-"+target;
      Translator client=translators.get(pair);
      if(client==null){
        if(translators.size()>=20){fail(key);return;}
        client=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(target).build());translators.put(pair,client);
      }
      final Translator tr=client;
      tr.downloadModelIfNeeded(new DownloadConditions.Builder().build())
        .addOnSuccessListener(v->{if(!stopped)tr.translate(text).addOnSuccessListener(t->finish(key,t)).addOnFailureListener(e->fail(key));})
        .addOnFailureListener(e->fail(key));
    }).addOnFailureListener(e->fail(key));
  }
  private void finish(String key,String value){if(stopped)return;pending.remove(key);failed.remove(key);cache.put(key,value);main.removeCallbacks(repaint);main.postDelayed(repaint,120);}
  private void fail(String key){if(stopped)return;pending.remove(key);if(failed.size()>300)failed.clear();failed.put(key,SystemClock.elapsedRealtime()+30000);if(active&&inWa)Toast.makeText(this,"לא ניתן לתרגם הודעה. בדוק חיבור להורדת מודל.",Toast.LENGTH_SHORT).show();}
  private WindowManager.LayoutParams params(int w,int h,boolean touch){
    int flags=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
    if(!touch)flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
    return new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,flags,PixelFormat.TRANSLUCENT);
  }
  private void showBubble(){
    if(bubble!=null)return;
    bubble=new TextView(this);bubble.setTextSize(16);bubble.setTextColor(Color.WHITE);bubble.setGravity(Gravity.CENTER);bubble.setContentDescription("BubbleTranslate — toggle translation");bubble.setElevation(dp(8));
    bubbleParams=params(dp(58),dp(58),true);bubbleParams.gravity=Gravity.TOP|Gravity.LEFT;int sw=getResources().getDisplayMetrics().widthPixels;int sh=getResources().getDisplayMetrics().heightPixels;bubbleParams.x=Math.max(0,sw-dp(64));bubbleParams.y=sh/2;
    bubble.setOnTouchListener(new View.OnTouchListener(){float x,y;int ox,oy;long start;boolean moved;
      public boolean onTouch(View v,android.view.MotionEvent e){
        switch(e.getActionMasked()){
          case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();ox=bubbleParams.x;oy=bubbleParams.y;start=SystemClock.uptimeMillis();moved=false;return true;
          case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-x,dy=e.getRawY()-y;if(Math.abs(dx)>dp(7)||Math.abs(dy)>dp(7))moved=true;if(moved){bubbleParams.x=Math.max(0,Math.min(getResources().getDisplayMetrics().widthPixels-dp(58),ox+(int)dx));bubbleParams.y=Math.max(0,Math.min(getResources().getDisplayMetrics().heightPixels-dp(90),oy+(int)dy));wm.updateViewLayout(bubble,bubbleParams);}return true;
          case MotionEvent.ACTION_UP:if(!moved){if(SystemClock.uptimeMillis()-start>650){Intent i=new Intent(TranslateService.this,MainActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}else{v.performClick();toggle();}}return true;
          case MotionEvent.ACTION_CANCEL:return true;
        }return true;
      }
    });
    updateBubble();try{wm.addView(bubble,bubbleParams);}catch(Exception e){bubble=null;}
  }
  private void updateBubble(){if(bubble==null)return;GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(active?0xff00876b:0xff345de5);d.setStroke(dp(2),Color.WHITE);bubble.setBackground(d);bubble.setText(active&&!pending.isEmpty()?"…":active?"✓ A":"A 文");}
  private void toggle(){active=!active;updateBubble();if(active){Toast.makeText(this,"תרגום פעיל • Google Translate",Toast.LENGTH_SHORT).show();scan();}else removeLayer();}
  private void showLayer(){if(layer!=null)return;layer=new Layer(this);WindowManager.LayoutParams p=params(-1,-1,false);p.gravity=Gravity.TOP|Gravity.LEFT;try{wm.addView(layer,p);if(bubble!=null){wm.removeView(bubble);wm.addView(bubble,bubbleParams);}}catch(Exception e){removeLayer();}}
  private void removeLayer(){if(layer!=null){try{wm.removeView(layer);}catch(Exception ignored){}layer=null;}}
  private void hide(){removeLayer();if(bubble!=null){try{wm.removeView(bubble);}catch(Exception ignored){}bubble=null;}}
  @Override public void onInterrupt(){active=false;hide();}
  @Override public void onDestroy(){stopped=true;main.removeCallbacksAndMessages(null);hide();if(identifier!=null)identifier.close();for(Translator t:translators.values())t.close();cache.clear();pending.clear();failed.clear();super.onDestroy();}
  class Layer extends View {
    private List<Item> items=Collections.emptyList();private final Paint background=new Paint(Paint.ANTI_ALIAS_FLAG);private final TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    Layer(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);}
    void setItems(List<Item> data){items=data;invalidate();}
    @Override protected void onDraw(Canvas canvas){
      super.onDraw(canvas);int[] offset=new int[2];getLocationOnScreen(offset);boolean dark=getSharedPreferences("settings",MODE_PRIVATE).getBoolean("dark",false);
      background.setColor(dark?0xff24353c:0xfff1f5f9);paint.setColor(dark?0xfff5f5f5:0xff16242e);
      for(Item it:items){Rect r=new Rect(it.bounds);r.offset(-offset[0],-offset[1]);if(r.top<0||r.bottom>getHeight()||r.left<0||r.right>getWidth())continue;
        int pad=dp(2),w=r.width()-2*pad,h=r.height()-2*pad;if(w<4||h<4)continue;
        StaticLayout layout=null;
        for(int sp=16;sp>=9;sp--){paint.setTextSize(sp*getResources().getDisplayMetrics().scaledDensity);layout=StaticLayout.Builder.obtain(it.text,0,it.text.length(),paint,w).setIncludePad(false).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();if(layout.getHeight()<=h)break;}
        canvas.save();canvas.clipRect(r);canvas.drawRect(r,background);canvas.translate(r.left+pad,r.top+pad);
        if(layout!=null&&layout.getHeight()<=h)layout.draw(canvas);
        else{paint.setTextSize(9*getResources().getDisplayMetrics().scaledDensity);int lines=Math.max(1,(int)(h/Math.max(1,paint.getFontSpacing())));StaticLayout clipped=StaticLayout.Builder.obtain(it.text,0,it.text.length(),paint,w).setIncludePad(false).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build();clipped.draw(canvas);}
        canvas.restore();
      }
    }
  }
}
