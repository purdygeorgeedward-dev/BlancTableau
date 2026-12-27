package com.purdydesign.dusty;

import android.app.AlertDialog;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Bitmap;
import java.io.File;
import java.io.IOException;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

/** Draft controls update a local sample; Apply is the only write to preferences. */
final class VisualStyleDialog {
 private final MainActivity activity;
 private final String prefix;
 private Spinner family;
 private SeekBar size;
 private TextView sample, percent;
 private Button paletteButton, textButton, backgroundButton, imageButton;
 private final File savedImage;
 private BackgroundImage.Draft newImage;
 private Bitmap image;
 private boolean cleared;
 private AlertDialog styleDialog;
 private boolean importing;
 private String text, background;

 VisualStyleDialog(MainActivity activity) {
  this.activity = activity;
  prefix = activity.keyPrefix();
  text = VisualStyle.color(activity.prefs().getString(prefix + "visual.text", ""));
  background = VisualStyle.color(activity.prefs().getString(prefix + "visual.background", ""));
  savedImage = BackgroundImage.current(activity,prefix);
  image = BackgroundImage.decode(savedImage);
 }

 private int dp(int value) { return Math.round(value*activity.getResources().getDisplayMetrics().density); }

 void show() {
  LinearLayout box = new LinearLayout(activity);
  box.setOrientation(LinearLayout.VERTICAL);
  box.setPadding(dp(20), dp(8), dp(20), 0);
  sample = new TextView(activity);
  sample.setText("The quick brown fox jumps over the lazy dog.");
  sample.setPadding(dp(12), dp(12), dp(12), dp(12));
  box.addView(sample, new LinearLayout.LayoutParams(-1,-2));

  family = new Spinner(activity);
  ArrayAdapter<String> choices = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, VisualStyle.FONT_NAMES);
  choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
  family.setAdapter(choices);
  family.setSelection(VisualStyle.fontIndex(activity.prefs().getString(prefix + "visual.font", "")));
  row(box, "Font", family);

  LinearLayout scale = new LinearLayout(activity);
  scale.setGravity(android.view.Gravity.CENTER_VERTICAL);
  size = new SeekBar(activity);
  size.setMax(250);
  size.setProgress(activity.visualTextZoom()-50);
  size.setContentDescription("Text size");
  scale.addView(size, new LinearLayout.LayoutParams(0,dp(48),1));
  percent = new TextView(activity);
  percent.setGravity(android.view.Gravity.END);
  scale.addView(percent, new LinearLayout.LayoutParams(dp(55),-2));
  row(box, "Size", scale);

  paletteButton = new Button(activity);
  paletteButton.setOnClickListener(v -> pickPalette());
  row(box, "Palette", paletteButton);
  textButton = new Button(activity);
  backgroundButton = new Button(activity);
  textButton.setOnClickListener(v -> pickColor(true));
  backgroundButton.setOnClickListener(v -> pickColor(false));
  row(box, "Text color", textButton);
  row(box, "Chat background", backgroundButton);
  imageButton = new Button(activity);
  imageButton.setOnClickListener(v -> pickImage());
  row(box, "Background image", imageButton);
  Button advanced = new Button(activity);
  advanced.setText("Advanced");
  advanced.setOnClickListener(v -> activity.advancedTextSettings());
  box.addView(advanced, new LinearLayout.LayoutParams(-2,-2));

  family.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
   public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { refresh(); }
   public void onNothingSelected(AdapterView<?> parent) { refresh(); }
  });
  size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
   public void onProgressChanged(SeekBar bar, int value, boolean fromUser) { refresh(); }
   public void onStartTrackingTouch(SeekBar bar) {}
   public void onStopTrackingTouch(SeekBar bar) {}
  });

  ScrollView scroll = new ScrollView(activity);
  scroll.addView(box);
  AlertDialog d = new AlertDialog.Builder(activity).setTitle("Visual Style").setView(scroll)
   .setNegativeButton("Cancel",null)
   .setNeutralButton("Reset",null)
   .setPositiveButton("Apply",null).create();
  styleDialog = d;
  d.setOnDismissListener(ignored -> discardDraft());
  refresh();
  d.show();
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   if (importing) return;
   try {
    if (newImage != null) BackgroundImage.commit(newImage,savedImage);
    else if (cleared) BackgroundImage.clear(savedImage);
   } catch (IOException e) {
    Toast.makeText(activity,e.getMessage(),Toast.LENGTH_SHORT).show();
    return;
   }
   activity.prefs().edit().putString(prefix + "visual.font", VisualStyle.fontValue(family.getSelectedItemPosition()))
      .putString(prefix + "visual.size", String.valueOf(size.getProgress()+50))
      .putString(prefix + "visual.text",text).putString(prefix + "visual.background",background).apply();
   activity.applyTextZoom();
   activity.reloadBackgroundImage();
   activity.filter();
   d.dismiss();
  });
  d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
   family.setSelection(0);
   size.setProgress(50);
   text = ""; background = "";
   clearImage();
   refresh();
  });
 }

 private void row(LinearLayout box, String name, View control) {
  LinearLayout row = new LinearLayout(activity);
  row.setGravity(android.view.Gravity.CENTER_VERTICAL);
  TextView label = new TextView(activity);
  label.setText(name);
  if (control.getId() == View.NO_ID) control.setId(View.generateViewId());
  label.setLabelFor(control.getId());
  row.addView(label, new LinearLayout.LayoutParams(dp(112),-2));
  row.addView(control, new LinearLayout.LayoutParams(0,-2,1));
  box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,-2));
 }

 private void refresh() {
  int zoom = size.getProgress()+50;
  String font = VisualStyle.fontValue(family.getSelectedItemPosition());
  boolean dark = (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
      == Configuration.UI_MODE_NIGHT_YES;
  sample.setTypeface(font.isEmpty() ? Typeface.DEFAULT : Typeface.create(font,Typeface.NORMAL));
  sample.setTextSize(16f*zoom/100f);
  sample.setTextColor(text.isEmpty() ? (dark ? Color.WHITE : Color.BLACK) : Color.parseColor(text));
  if (image != null) sample.setBackground(BackgroundImage.preview(image));
  else sample.setBackgroundColor(background.isEmpty() ? (dark ? 0xff202124 : Color.WHITE) : Color.parseColor(background));
  imageButton.setText(importing ? "Loading…" : image != null ? "Image selected" : "None");
  imageButton.setEnabled(!importing);
  percent.setText(zoom + "%");
  paletteButton.setText(VisualStyle.paletteName(text, background));
  textButton.setText(text.isEmpty() ? "Site default" : text);
  backgroundButton.setText(background.isEmpty() ? "Site default" : background);
 }

 private void assign(boolean foreground,String choice) {
  if (foreground) text = choice; else background = choice;
  refresh();
 }
 private void discardDraft() {
  if (newImage != null) { newImage.discard(); newImage=null; }
 }
 private void clearImage() {
  discardDraft(); image=null; cleared=true;
 }
 private void pickImage() {
  new AlertDialog.Builder(activity).setTitle("Background image")
   .setItems(new String[]{"Choose image…","None"},(d,i) -> {
    if (i == 1) { clearImage(); refresh(); return; }
    activity.chooseBackgroundImage(uri -> {
     if (uri == null || !styleDialog.isShowing()) return;
     importing=true;
     styleDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
     styleDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
     refresh();
     new Thread(() -> {
      BackgroundImage.Draft loaded=null;
      String error=null;
      try { loaded=BackgroundImage.importRaster(activity.getApplicationContext(),uri); }
      catch (IOException | RuntimeException e) { error=e.getMessage(); }
      final BackgroundImage.Draft result=loaded;
      final String problem=error;
      activity.runOnUiThread(() -> {
       importing=false;
       if (!styleDialog.isShowing() || activity.isFinishing() || activity.isDestroyed()) {
        if (result!=null) result.discard();
        return;
       }
       if (result != null) {
        discardDraft(); newImage=result; image=result.bitmap; cleared=false;
       } else Toast.makeText(activity,problem==null ? "Could not load image" : problem,Toast.LENGTH_LONG).show();
       styleDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
       styleDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);
       refresh();
      });
     },"visual-background-import").start();
    });
   }).setNegativeButton("Cancel",null).show();
 }
 private void pickPalette() {
  new AlertDialog.Builder(activity).setTitle("Palette")
   .setItems(VisualStyle.PALETTE_NAMES,(dialog,index) -> {
    text = VisualStyle.paletteText(index);
    background = VisualStyle.paletteBackground(index);
    refresh();
   }).setNegativeButton("Cancel",null).show();
 }
 private void pickColor(boolean foreground) {
  String[] labels = {"Site default","Black","White","Charcoal","Ivory","Blue","Choose color…","Custom hex…"};
  String[] values = {"","#000000","#FFFFFF","#202124","#FFF6E5","#1368E8"};
  new AlertDialog.Builder(activity).setTitle(foreground ? "Text color" : "Chat background")
   .setItems(labels,(d,i)-> { if(i < values.length) assign(foreground,values[i]); else if(i == values.length) chooseColor(foreground); else customColor(foreground); })
   .setNegativeButton("Cancel",null).show();
 }
 /** Native RGB sliders allow every opaque RGB color, with a live preview. */
 private void chooseColor(boolean foreground) {
  boolean dark = (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
      == Configuration.UI_MODE_NIGHT_YES;
  String current = foreground ? text : background;
  int initial = current.isEmpty() ? (foreground ? (dark ? Color.WHITE : Color.BLACK)
      : (dark ? 0xff202124 : Color.WHITE)) : Color.parseColor(current);
  int[] channels = {Color.red(initial), Color.green(initial), Color.blue(initial)};
  LinearLayout box = new LinearLayout(activity);
  box.setOrientation(LinearLayout.VERTICAL);
  box.setPadding(dp(20),dp(10),dp(20),0);
  TextView preview = new TextView(activity);
  preview.setGravity(android.view.Gravity.CENTER);
  preview.setPadding(dp(8),dp(12),dp(8),dp(12));
  box.addView(preview, new LinearLayout.LayoutParams(-1,-2));
  Runnable update = () -> {
   String hex = VisualStyle.rgb(channels[0],channels[1],channels[2]);
   int color = Color.parseColor(hex);
   preview.setBackgroundColor(color);
   preview.setTextColor(Color.luminance(color) > 0.179f ? Color.BLACK : Color.WHITE);
   preview.setText(hex);
  };
  String[] labels = {"Red","Green","Blue"};
  for (int i=0; i<channels.length; i++) {
   final int index = i;
   LinearLayout controls = new LinearLayout(activity);
   controls.setGravity(android.view.Gravity.CENTER_VERTICAL);
   SeekBar slider = new SeekBar(activity);
   slider.setMax(255);
   slider.setProgress(channels[i]);
   slider.setContentDescription(labels[i]);
   controls.addView(slider,new LinearLayout.LayoutParams(0,dp(48),1));
   TextView value = new TextView(activity);
   value.setText(String.valueOf(channels[i]));
   value.setGravity(android.view.Gravity.END);
   controls.addView(value,new LinearLayout.LayoutParams(dp(40),-2));
   row(box,labels[i],controls);
   slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
    public void onProgressChanged(SeekBar bar,int progress,boolean fromUser) {
     channels[index]=progress;
     value.setText(String.valueOf(progress));
     update.run();
    }
    public void onStartTrackingTouch(SeekBar bar) {}
    public void onStopTrackingTouch(SeekBar bar) {}
   });
  }
  update.run();
  ScrollView scroll = new ScrollView(activity);
  scroll.addView(box);
  new AlertDialog.Builder(activity).setTitle(foreground ? "Text color" : "Chat background")
   .setView(scroll).setNegativeButton("Cancel",null)
   .setPositiveButton("Use color",(dialog,which) ->
    assign(foreground,VisualStyle.rgb(channels[0],channels[1],channels[2]))).show();
 }
 private void customColor(boolean foreground) {
  EditText edit = new EditText(activity);
  edit.setSingleLine();
  edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
  edit.setHint("#RRGGBB");
  edit.setText(foreground ? text : background);
  LinearLayout wrap = new LinearLayout(activity);
  wrap.setPadding(dp(20),0,dp(20),0);
  wrap.addView(edit,new LinearLayout.LayoutParams(-1,-2));
  AlertDialog d = new AlertDialog.Builder(activity).setTitle("Custom hex").setView(wrap)
    .setNegativeButton("Cancel",null).setPositiveButton("Use color",null).create();
  d.show();
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   String value = VisualStyle.color(edit.getText().toString());
   if(value.isEmpty()) { edit.setError("Enter six hex digits"); return; }
   assign(foreground,value);
   d.dismiss();
  });
 }
}
