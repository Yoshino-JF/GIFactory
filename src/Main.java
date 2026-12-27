package studio.clipgif.local;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.antonkarpenko.ffmpegkit.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class Main extends Activity {
    static final long DEFAULT_CLIP_MS=15_000;
    static final int BG=0xfff6f5fb, INK=0xff211e35, MUTED=0xff68647d, PURPLE=0xff6342de, LILAC=0xffede9ff, WHITE=-1;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    volatile boolean stop,dead;
    volatile boolean busy;
    boolean ready;
    int width=480,fps=12;
    static final long TARGET=5_000_000;
    boolean smart=true;
    double aspect=1;
    LinearLayout manual;
    TextView autoMode,customMode,tip;
    long duration;
    File input,palette,result,poster;
    LinearLayout page,range,options,buttons;
    ScrollView scroll;
    FrameLayout hero;
    TextView status,action,share,more;
    EditText from,to;
    Timeline timeline;
    ImageView still;
    volatile int generation,seekId;
    ProgressBar bar;
    Uri saved;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable box(int color,int radius){
        GradientDrawable g=new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radius)); return g;
    }
    TextView label(String s,int size,int color,boolean bold){
        TextView v=new TextView(this); v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    LinearLayout line(boolean vertical){
        LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?1:0);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    void add(LinearLayout parent,View v,int h,int gap){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,h<0?h:dp(h));p.topMargin=dp(gap);parent.addView(v,p);
    }
    void flex(LinearLayout parent,View v,int h,int left){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(h),1);p.leftMargin=dp(left);parent.addView(v,p);
    }
    TextView button(String s,int bg,int fg){
        TextView v=label(s,16,fg,true);v.setGravity(Gravity.CENTER);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),box(bg,16),null));return v;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        File dir=new File(getCacheDir(),UUID.randomUUID().toString());dir.mkdirs();
        input=new File(dir,"movie");palette=new File(dir,"colors.png");result=new File(dir,"clip.gif");poster=new File(dir,"still.jpg");
        scroll=new ScrollView(this);scroll.setBackgroundColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        page=line(true);page.setPadding(dp(20),dp(20),dp(20),dp(28));scroll.addView(page);
        LinearLayout head=line(false);add(page,head,42,0);
        ImageView logo=new ImageView(this);logo.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        head.addView(logo,dp(36),dp(36));flex(head,label("GIFactory",23,INK,true),42,10);
        TextView files=label("从文件选择",14,PURPLE,true);files.setGravity(Gravity.CENTER);
        files.setOnClickListener(v->pickFile());head.addView(files,dp(96),dp(42));
        hero=new FrameLayout(this);hero.setBackground(box(LILAC,24));hero.setClipToOutline(true);
        add(page,hero,186,20);hero.setOnClickListener(v->pick());
        empty();
        range=line(true);range.setVisibility(View.GONE);add(page,range,-2,16);
        LinearLayout times=line(false);add(range,times,32,0);
        flex(times,label("拖动两端截取 · 秒",14,INK,true),32,0);
        more=label("整段",14,PURPLE,true);more.setOnClickListener(v->{if(!busy){from.setText("0");to.setText(duration>0?seconds(duration):"");timeline.seek(0);}});
        times.addView(more);
        timeline=new Timeline();add(range,timeline,58,4);
        LinearLayout fields=line(false);add(range,fields,42,6);
        from=field("开始");to=field("结束");flex(fields,from,46,0);fields.addView(label("   →   ",18,MUTED,false));flex(fields,to,46,0);
        TextWatcher watch=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                timeline.invalidate();
                if(ready&&!busy&&timeline.drag==0&&duration>0){
                    try{timeline.seek(s==from.getText()?millis(from):millis(to));}catch(NumberFormatException ignored){}
                }
            }
        };
        from.addTextChangedListener(watch);to.addTextChangedListener(watch);
        options=line(true);options.setBackground(box(WHITE,22));options.setPadding(dp(16),dp(16),dp(16),dp(16));add(page,options,-2,18);
        LinearLayout modes=line(false);add(options,modes,44,0);
        autoMode=button("智能模式",PURPLE,WHITE);customMode=button("手动设置",BG,MUTED);
        flex(modes,autoMode,44,0);flex(modes,customMode,44,8);
        autoMode.setOnClickListener(v->mode(true));customMode.setOnClickListener(v->mode(false));
        tip=label("目标 ≤ 5 MB  ·  自动调整尺寸和帧率",13,MUTED,false);
        tip.setGravity(Gravity.CENTER);add(options,tip,-2,14);
        manual=line(true);add(options,manual,-2,14);
        choice("画面宽度","px",new int[]{320,480,720,1080,1440,0},true);
        choice("每秒帧数","fps",new int[]{8,12,20,25,30,50},false);
        mode(true);
        status=label("自动保持比例  ·  无限循环  ·  无声",13,MUTED,false);status.setGravity(Gravity.CENTER);add(page,status,-2,16);
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setProgressTintList(ColorStateList.valueOf(PURPLE));bar.setVisibility(View.GONE);add(page,bar,8,8);
        action=button("从相册选择视频",PURPLE,WHITE);add(page,action,54,14);
        action.setOnClickListener(v->{
            if(busy){stop=true;action.setText("正在取消…");FFmpegKit.cancel();}
            else if(ready) export(); else pick();
        });
        buttons=line(false);add(page,buttons,50,10);buttons.setVisibility(View.GONE);
        TextView preview=button("查看 GIF",LILAC,PURPLE);flex(buttons,preview,50,0);
        preview.setOnClickListener(v->{
            try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(saved,"image/gif").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
            catch(ActivityNotFoundException e){status.setText("请在相册 GIFactory 中查看");}
        });
        share=button("分享 GIF",LILAC,PURPLE);flex(buttons,share,50,10);
        share.setOnClickListener(v->startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("image/gif").putExtra(Intent.EXTRA_STREAM,saved).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"分享 GIF")));
        setContentView(scroll);
    }
    EditText field(String hint){
        EditText v=new EditText(this);v.setHint(hint);v.setContentDescription(hint+"秒");v.setTextSize(16);
        v.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);v.setSingleLine();v.setTextColor(INK);
        v.setGravity(Gravity.CENTER);v.setBackground(box(WHITE,12));v.setSelectAllOnFocus(true);return v;
    }
    void empty(){
        hero.removeAllViews();
        LinearLayout center=line(true);center.setGravity(Gravity.CENTER);hero.addView(center,-1,-1);
        View art=new View(this){
            protected void onDraw(Canvas c){
                Paint p=new Paint(3);c.translate(getWidth()/2f,getHeight()/2f);c.scale(dp(100)/100f,dp(100)/100f);
                c.save();c.rotate(-13);p.setColor(0xffb4a4ff);c.drawRoundRect(-41,-30,30,20,11,11,p);c.restore();
                c.rotate(7);p.setColor(PURPLE);c.drawRoundRect(-32,-23,40,27,11,11,p);
                Path play=new Path();play.moveTo(-3,-9);play.lineTo(15,2);play.lineTo(-3,13);play.close();p.setColor(WHITE);c.drawPath(play,p);
                p.setColor(0xffc9ff85);c.drawCircle(37,23,13,p);p.setColor(INK);p.setStrokeWidth(2.6f);c.drawLine(31,23,43,23,p);c.drawLine(37,17,37,29,p);
            }
        };
        center.addView(art,dp(136),dp(86));center.addView(label("轻触添加视频",18,INK,true),-2,-2);
        TextView hint=label("MP4  ·  MOV  ·  MKV  ·  WEBM 等",12,MUTED,false);hint.setPadding(0,dp(8),0,0);center.addView(hint,-2,-2);
    }
    void mode(boolean auto){
        if(busy)return;
        smart=auto;
        for(TextView b:new TextView[]{autoMode,customMode}){
            boolean on=(b==autoMode)==auto;
            b.setBackground(box(on?PURPLE:BG,14));b.setTextColor(on?WHITE:MUTED);
        }
        tip.setVisibility(auto?View.VISIBLE:View.GONE);
        manual.setVisibility(auto?View.GONE:View.VISIBLE);
    }
    void choice(String title,String unit,int[] values,boolean size){
        LinearLayout row=line(false);add(manual,row,46,size?0:8);
        flex(row,label(title,15,INK,true),46,0);
        String[] items=new String[values.length];
        for(int i=0;i<items.length;i++)items[i]=values[i]==0?"原始尺寸":values[i]+" "+unit;
        TextView selected=button(items[1]+"  ▾",LILAC,PURPLE);flex(row,selected,46,0);
        selected.setOnClickListener(v->{
            if(busy)return;
            new AlertDialog.Builder(this).setTitle(title).setItems(items,(dialog,i)->{
                if(size)width=values[i];else fps=values[i];
                selected.setText(items[i]+"  ▾");
            }).show();
        });
    }
    void pick(){
        if(busy)return;
        // Some older Android releases also provide the modular system photo picker.
        if(openPicker(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("video/*")))return;
        if(openPicker(new Intent(Intent.ACTION_PICK).setDataAndType(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,"video/*")))return;
        pickFile();
    }
    boolean openPicker(Intent intent){
        try{startActivityForResult(intent,1);return true;}
        catch(ActivityNotFoundException|SecurityException unavailable){return false;}
    }
    void pickFile(){
        if(!busy&&!openPicker(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")))
            status.setText("无法打开文件选择器，请检查系统文件应用");
    }
    void ui(Runnable task){runOnUiThread(()->{if(!dead)task.run();});}
    void state(boolean working,String msg){
        busy=working;status.setText(msg);bar.setVisibility(working?View.VISIBLE:View.GONE);
        action.setText(working?"取消":ready?"导出 GIF":"从相册选择视频");
        from.setEnabled(!working);to.setEnabled(!working);options.setAlpha(working?.55f:1f);
        if(working){stop=false;bar.setIndeterminate(true);buttons.setVisibility(View.GONE);}
        if(ready&&(working||buttons.getVisibility()==View.VISIBLE))scroll.post(()->scroll.smoothScrollTo(0,page.getHeight()));
        getWindow().getDecorView().setKeepScreenOn(working);
    }
    String seconds(long ms){return java.math.BigDecimal.valueOf(ms,3).stripTrailingZeros().toPlainString();}
    void check() throws IOException {if(stop||dead)throw new InterruptedIOException();}
    void transfer(InputStream source,OutputStream dest)throws IOException{
        try(InputStream in=source;OutputStream out=dest){
            if(in==null||out==null)throw new IOException();
            byte[] buf=new byte[131072];int n;
            while((n=in.read(buf))!=-1){check();out.write(buf,0,n);}
        }
    }
    void run(String... args)throws IOException{
        check();
        FFmpegSession session=FFmpegKit.executeWithArguments(args);
        if(!ReturnCode.isSuccess(session.getReturnCode()))throw new IOException(session.getOutput());
        check();
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(code!=RESULT_OK||data==null||data.getData()==null)return;
        generation++;seekId++;
        Uri uri=data.getData();ready=false;range.setVisibility(View.GONE);empty();state(true,"正在读取视频…");
        worker.execute(()->{
            try{
                transfer(getContentResolver().openInputStream(uri),new FileOutputStream(input));check();
                FFmpegKitConfig.setSessionHistorySize(3);
                MediaInformation media=FFprobeKit.getMediaInformation(input.getPath()).getMediaInformation();
                if(media==null)throw new IOException();
                long ms=0;
                try{ms=Math.round(Double.parseDouble(media.getDuration())*1000);}catch(Exception ignored){}
                long length=Math.max(0,ms);
                run("-v","error","-y","-protocol_whitelist","file","-i",input.getPath(),"-map","0:V:0","-frames:v","1","-vf","scale=640:640:force_original_aspect_ratio=decrease","-threads","1",poster.getPath());
                Bitmap bitmap=BitmapFactory.decodeFile(poster.getPath());if(bitmap==null)throw new IOException();
                ui(()->{
                    duration=length;aspect=(double)bitmap.getWidth()/bitmap.getHeight();hero.removeAllViews();
                    ImageView img=still=new ImageView(this);img.setBackgroundColor(INK);img.setImageBitmap(bitmap);hero.addView(img,-1,-1);
                    TextView tag=label("更换视频",13,WHITE,true);tag.setGravity(Gravity.CENTER);tag.setBackground(box(0xaa17132c,14));
                    FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(dp(84),dp(32),Gravity.BOTTOM|Gravity.RIGHT);params.setMargins(0,0,dp(12),dp(12));hero.addView(tag,params);
                    range.setVisibility(View.VISIBLE);from.setText("0");
                    to.setText(seconds(length>0?Math.min(DEFAULT_CLIP_MS,length):DEFAULT_CLIP_MS));
                    more.setText(length>0?"整段 · "+seconds(length)+" 秒":"整段");
                    ready=true;
                    scroll.post(()->scroll.scrollTo(0,hero.getTop()-dp(6)));
                    state(false,length==0?"时长未知，默认最多取 15 秒":length>DEFAULT_CLIP_MS?"默认截取前 15 秒，可拖动调整":"已选中整段视频");
                    timeline.init(bitmap);
                });
            }catch(Exception|LinkageError e){
                input.delete();failure(e,"读取失败，请检查格式、文件及可用空间");
            }
        });
    }
    void failure(Throwable e,String msg){
        if(!stop)android.util.Log.e("GIFactory",msg,e);
        ui(()->state(false,stop?"已取消":msg));
    }
    long millis(EditText field){
        double n=Double.parseDouble(field.getText().toString().replace(',','.'));
        if(!Double.isFinite(n)||n<0||n>1e8)throw new NumberFormatException();
        return Math.round(n*1000);
    }
    class Timeline extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final Bitmap[] frames=new Bitmap[8];
        int drag;
        final int pad=dp(12);
        Timeline(){super(Main.this);setContentDescription("截取范围，拖动左右手柄或在下方输入起止秒数");}
        void init(Bitmap first){
            drag=0;Arrays.fill(frames,first);invalidate();
            setVisibility(duration>0?VISIBLE:GONE);
            if(duration<=0)return;
            int gen=generation;
            for(int i=1;i<frames.length;i++){
                int index=i;long t=duration*i/frames.length;
                worker.execute(()->{
                    if(gen!=generation||dead||busy)return;
                    Bitmap b=frame(t,144);
                    if(b!=null)ui(()->{if(gen==generation){frames[index]=b;invalidate();}});
                });
            }
        }
        Bitmap frame(long t,int size){
            try{
                run("-v","error","-y","-protocol_whitelist","file","-ss",seconds(t),"-i",input.getPath(),"-map","0:V:0","-frames:v","1","-vf","scale="+size+":"+size+":force_original_aspect_ratio=decrease","-threads","1",poster.getPath());
                return BitmapFactory.decodeFile(poster.getPath());
            }catch(Exception e){return null;}
        }
        void seek(long time){
            int id=++seekId,gen=generation;
            long t=Math.max(0,Math.min(time,duration-40));
            worker.execute(()->{
                if(id!=seekId||dead||busy)return;
                Bitmap b=frame(t,640);
                if(b!=null)ui(()->{if(gen==generation)still.setImageBitmap(b);});
            });
        }
        long value(boolean left){
            try{return Math.min(duration,millis(left?from:to));}
            catch(NumberFormatException e){return left?0:duration;}
        }
        float x(long t){return pad+(getWidth()-2*pad)*(float)t/Math.max(1,duration);}
        @Override protected void onDraw(Canvas c){
            int h=getHeight(),w=getWidth();
            float a=x(value(true)),b=Math.max(a,x(value(false)));
            paint.setColor(WHITE);
            for(int i=0;i<frames.length;i++){
                Bitmap f=frames[i];if(f==null)continue;
                float l=pad+(w-2*pad)*i/8f,r=pad+(w-2*pad)*(i+1)/8f;
                float k=Math.max((r-l)/f.getWidth(),(float)h/f.getHeight());
                float dx=f.getWidth()*k/2,dy=f.getHeight()*k/2,m=(l+r)/2;
                c.save();c.clipRect(l,0,r,h);
                c.drawBitmap(f,null,new RectF(m-dx,h/2f-dy,m+dx,h/2f+dy),paint);c.restore();
            }
            paint.setColor(0xa0211e35);c.drawRect(pad,0,a,h,paint);c.drawRect(b,0,w-pad,h,paint);
            paint.setColor(PURPLE);c.drawRect(a,0,b,dp(3),paint);c.drawRect(a,h-dp(3),b,h,paint);
            for(float mid:new float[]{a-pad/2f,b+pad/2f}){
                paint.setColor(PURPLE);c.drawRoundRect(mid-pad*.55f,0,mid+pad*.55f,h,dp(4),dp(4),paint);
                paint.setColor(WHITE);c.drawRect(mid-dp(1),h*.33f,mid+dp(1),h*.67f,paint);
            }
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            if(busy||duration<=0)return false;
            int type=event.getActionMasked();
            float pos=event.getX();
            if(type==MotionEvent.ACTION_DOWN){
                getParent().requestDisallowInterceptTouchEvent(true);
                drag=pos<(x(value(true))+x(value(false)))/2?1:2;
                from.clearFocus();to.clearFocus();
                getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(),0);
            }
            if(drag!=0&&type!=MotionEvent.ACTION_CANCEL){
                long t=Math.round((pos-pad)*duration/(getWidth()-2f*pad));
                long gap=Math.min(100,duration);
                if(drag==1){
                    t=Math.max(0,Math.min(t,value(false)-gap));from.setText(seconds(t));
                }else{
                    t=Math.min(duration,Math.max(t,value(true)+gap));to.setText(seconds(t));
                }
                seek(t);
            }
            if(type==MotionEvent.ACTION_UP||type==MotionEvent.ACTION_CANCEL){
                drag=0;getParent().requestDisallowInterceptTouchEvent(false);
            }
            return true;
        }
    }
    void export(){
        long start,end;
        try{
            start=millis(from);end=to.length()==0?duration:millis(to);
            if((end<=start && (to.length()>0||duration>0))||(duration>0&&end>duration))throw new NumberFormatException();
        }catch(NumberFormatException e){status.setText("请检查起止秒数，结束时间需在视频范围内");return;}
        if(end==0||end-start>30000||(!smart&&(width==0||width>=1080||fps>=30))){
            new AlertDialog.Builder(this).setMessage("当前设置可能生成较大的 GIF，转换期间请保持应用在前台。").setPositiveButton("继续导出",(d,i)->convert(start,end)).setNegativeButton("返回",null).show();
        }else convert(start,end);
    }
    void convert(long start,long end){
        state(true,"正在分析颜色…");
        boolean auto=smart;
        worker.execute(()->{
            boolean saving=false;
            try{
                double seconds=end>0?(end-start)/1000.0:10;
                int rate=auto?(seconds<=3?20:seconds<=6?15:seconds<=12?12:seconds<=25?10:8):fps;
                // Estimate pixels per frame, then measure actual encoded bytes before publishing.
                int w=auto?Math.max(128,Math.min(720,(int)Math.sqrt(TARGET*aspect/(0.42*seconds*rate))/8*8)):width;
                for(int attempt=0;attempt<4;attempt++){
                    encode(start,end,w,rate,auto);
                    if(result.length()<20)throw new IOException();
                    if(!auto||result.length()<=TARGET||attempt==3)break;
                    double ratio=TARGET/(double)result.length();
                    int nextRate=Math.max(6,(int)Math.floor(rate*Math.pow(ratio,0.3)));
                    int nextWidth=Math.max(96,(int)(w*Math.sqrt(ratio*rate/nextRate)*0.93)/8*8);
                    if(nextWidth>=w&&nextRate>=rate)break;
                    w=nextWidth;rate=nextRate;
                    ui(()->{bar.setProgress(0);status.setText("正在优化体积，保留完整选段…");});
                }
                saving=true;long bytes=result.length();
                int actualRate=rate;
                Uri uri=publish();
                String msg=String.format(Locale.US,"已保存 · %.2f MB · %d fps",bytes/1e6,actualRate)
                    +(auto&&bytes>TARGET?"（超出目标）":"");
                ui(()->{saved=uri;buttons.setVisibility(View.VISIBLE);state(false,msg);});
            }catch(Exception|LinkageError e){failure(e,saving?"保存失败，请检查可用空间":"转换失败，请检查片段、编码及存储空间");}
            finally{FFmpegKitConfig.enableStatisticsCallback(null);result.delete();palette.delete();}
        });
    }
    void encode(long start,long end,int w,int rate,boolean auto)throws IOException{
                String scale=w==0?"":",scale="+(auto?"'min(iw,"+w+")'":w)+":-1:flags=lanczos";
                String filter="fps="+rate+":round=up"+scale+",setsar=1";
                List<String> base=new ArrayList<>(Arrays.asList("-v","error","-y","-filter_threads","2","-filter_complex_threads","2","-protocol_whitelist","file","-ss",seconds(start)));
                if(end>0)Collections.addAll(base,"-t",seconds(end-start));
                Collections.addAll(base,"-i",input.getPath());
                // Two passes keep decoded frames out of the palette generator's queue.
                for(int pass=0;pass<2;pass++){
                    int phase=pass;
                    FFmpegKitConfig.enableStatisticsCallback(s->{
                        if(end<=start)return;
                        int pct=phase*50+(int)Math.min(49,Math.max(0,50*s.getTime()/(end-start)));
                        ui(()->{if(busy&&!stop){bar.setIndeterminate(false);bar.setProgress(pct);}});
                    });
                    List<String> cmd=new ArrayList<>(base);
                    if(pass==0) Collections.addAll(cmd,"-map","0:V:0","-vf",filter+",palettegen","-frames:v","1","-threads","1",palette.getPath());
                    else {
                        ui(()->status.setText("正在生成 GIF…"));
                        Collections.addAll(cmd,"-i",palette.getPath(),"-filter_complex","[0:V:0]"+filter+"[v];[v][1:v]paletteuse=dither=bayer:bayer_scale=3","-an","-loop","0",result.getPath());
                    }
                    run(cmd.toArray(new String[0]));
                }
    }
    Uri publish() throws IOException{
        ContentResolver cr=getContentResolver();ContentValues values=new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME,"GIFactory_"+System.currentTimeMillis()+".gif");
        values.put(MediaStore.Images.Media.MIME_TYPE,"image/gif");
        values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/GIFactory");
        values.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri uri=cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);if(uri==null)throw new IOException();
        try{
            transfer(new FileInputStream(result),cr.openOutputStream(uri));check();
            values.clear();values.put(MediaStore.Images.Media.IS_PENDING,0);
            if(cr.update(uri,values,null,null)!=1)throw new IOException();
            return uri;
        }catch(IOException|RuntimeException e){cr.delete(uri,null,null);throw e;}
    }
    @Override protected void onDestroy(){
        dead=true;stop=true;
        if(busy)FFmpegKit.cancel();
        worker.execute(()->{for(File f:new File[]{input,poster,palette,result})f.delete();input.getParentFile().delete();});
        worker.shutdown();super.onDestroy();
    }
}
