package com.bubbletranslate.app;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.graphics.Color;
import android.view.View;
import android.widget.*;
import com.google.mlkit.nl.translate.TranslateLanguage;
import java.util.*;

public class MainActivity extends Activity {
  private SharedPreferences prefs;
  private TextView status;
  int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
  TextView label(String t,int size){ TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(0xff15223c);v.setPadding(0,dp(8),0,dp(8));return v;}
  @Override public void onCreate(Bundle b){
    super.onCreate(b); prefs=getSharedPreferences("settings",MODE_PRIVATE);
    ScrollView scroll=new ScrollView(this); LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(24),dp(32),dp(24),dp(24));panel.setBackgroundColor(0xfff4f7ff);scroll.addView(panel);setContentView(scroll);
    panel.addView(label("BubbleTranslate",32));
    panel.addView(label("תרגום ישירות מעל הודעות WhatsApp",19));
    status=label("",16);panel.addView(status);
    panel.addView(label("שפת יעד / Target language",17));
    List<String> codes=new ArrayList<>(TranslateLanguage.getAllLanguages());
    Collections.sort(codes,Comparator.comparing(c -> Locale.forLanguageTag(c).getDisplayLanguage(new Locale("he"))));
    List<String> names=new ArrayList<>(); for(String c:codes)names.add(Locale.forLanguageTag(c).getDisplayLanguage(new Locale("he"))+" • "+c);
    Spinner spinner=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);spinner.setAdapter(adapter);int p=codes.indexOf(prefs.getString("target","he"));spinner.setSelection(Math.max(0,p));
    spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> a){} public void onItemSelected(AdapterView<?> a,View v,int i,long id){prefs.edit().putString("target",codes.get(i)).apply();}});panel.addView(spinner);
    Switch dark=new Switch(this);dark.setText("רקע כהה לתרגומים (WhatsApp במצב כהה)");dark.setChecked(prefs.getBoolean("dark",false));dark.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("dark",on).apply());panel.addView(dark);
    panel.addView(label("פרטיות: שירות הנגישות נדרש לקריאת ההודעות הגלויות בלבד, לאחר הפעלת הבועה. אין שמירת היסטוריה או שליחת הודעות. מודלי שפה יורדים מהאינטרנט ומתרגמים מקומית. ניתן לכבות בכל עת בהגדרות.",15));
    Button enable=new Button(this);enable.setText("פתח הגדרות נגישות");enable.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));panel.addView(enable);
    Button wa=new Button(this);wa.setText("פתח WhatsApp");wa.setOnClickListener(v->{try{Intent i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("whatsapp://send"));i.setPackage("com.whatsapp");startActivity(i);}catch(Exception e){Toast.makeText(this,"פתח את WhatsApp ידנית",Toast.LENGTH_SHORT).show();}});panel.addView(wa);
    panel.addView(label("1. הפעל BubbleTranslate בהגדרות נגישות.\n2. פתח שיחה בוואטסאפ.\n3. לחץ על הבועה כדי לתרגם; לחץ שוב למקור.\n4. גרור את הבועה להזזה; לחיצה ארוכה פותחת הגדרות.\n\nגרסה ניסיונית: רק הודעות שנגישות דרך ממשק הנגישות. תרגום באמצעות Google Translate (ML Kit).",15));
  }
  @Override protected void onResume(){super.onResume();String s=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);status.setText(s!=null&&s.contains(getPackageName()+"/")?"שירות נגישות פעיל":"נדרשת הפעלת שירות נגישות");}
}
