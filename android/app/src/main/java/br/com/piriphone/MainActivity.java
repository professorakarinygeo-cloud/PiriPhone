package br.com.piriphone;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public class MainActivity extends Activity {
    private static final int INK=0xff201839, PURPLE=0xff6836ce, MUTED=0xff665d78;
    private LinearLayout root, results;
    private EditText key;
    private Spinner country;
    private TextView status;
    private Button search, owned;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final String[] names={"Estados Unidos (+1)","Canadá (+1)","Brasil (+55)","Reino Unido (+44)","Portugal (+351)","Alemanha (+49)","França (+33)","Espanha (+34)","México (+52)"};
    private final String[] codes={"US","CA","BR","GB","PT","DE","FR","ES","MX"};
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this); t.setText(s); t.setTextColor(color);t.setTextSize(size);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private void add(LinearLayout parent,View v,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(v,p);
    }
    private Button button(String text,boolean primary){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(16);b.setMinimumHeight(dp(52));
        b.setTextColor(primary?Color.WHITE:PURPLE);b.setBackground(bg(primary?PURPLE:0xffeee8fc,14));return b;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(0xfff5f1ff);getWindow().setNavigationBarColor(0xfff5f1ff);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24),dp(32),dp(24),dp(32));root.setBackgroundColor(0xfff5f1ff);scroll.addView(root);setContentView(scroll);
        add(root,label("PiriPhone",34,INK,true),0);
        add(root,label("Números de telefone",18,MUTED,false),3);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(18),dp(18),dp(18),dp(18));panel.setBackground(bg(Color.WHITE,22));add(root,panel,24);
        add(panel,label("Consultar números reais",21,INK,true),0);
        add(panel,label("Conecte sua conta Telnyx. Consultas não ativam números nem fazem pedidos.",14,MUTED,false),8);
        key=new EditText(this);key.setHint("Chave privada da Telnyx");key.setSingleLine(true);key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);key.setSaveEnabled(false);add(panel,key,10);
        country=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);country.setAdapter(adapter);add(panel,country,12);
        search=button("Consultar disponíveis",true);add(panel,search,16);search.setOnClickListener(v->query(false));
        owned=button("Meus números atribuídos",false);add(panel,owned,10);owned.setOnClickListener(v->query(true));
        status=label("Nenhum número consultado.",15,MUTED,false);add(root,status,20);
        results=new LinearLayout(this);results.setOrientation(1);add(root,results,8);
        LinearLayout local=new LinearLayout(this);local.setOrientation(1);local.setPadding(dp(18),dp(18),dp(18),dp(18));local.setBackground(bg(Color.WHITE,22));add(root,local,26);
        add(local,label("Gerador de ramais locais",20,INK,true),0);
        add(local,label("Identificadores internos de teste. Não são números telefônicos públicos e não recebem chamadas ou SMS.",14,MUTED,false),9);
        TextView extension=label("Ramal —",26,PURPLE,true);add(local,extension,12);
        Button generate=button("Gerar ramal",true);add(local,generate,12);
        generate.setOnClickListener(v->{
            android.content.SharedPreferences prefs=getSharedPreferences("local",MODE_PRIVATE);
            int n=prefs.getInt("next",1000);if(n>9999){extension.setText("Limite de ramais atingido");return;}
            prefs.edit().putInt("next",n+1).apply();extension.setText("Ramal "+n);
        });
    }
    private void query(boolean assigned){
        String token=key.getText().toString().trim();
        if(token.isEmpty()){status.setText("Informe a chave da sua própria conta.");return;}
        if(token.contains("\n")||token.contains("\r")){status.setText("Chave inválida.");return;}
        String code=codes[country.getSelectedItemPosition()];
        search.setEnabled(false);owned.setEnabled(false);results.removeAllViews();status.setText("Consultando a operadora…");
        worker.execute(()->{
            HttpsURLConnection c=null;
            try{
                String path=assigned?"/v2/phone_numbers?page%5Bsize%5D=50":"/v2/available_phone_numbers?filter%5Bcountry_code%5D="+code+"&filter%5Blimit%5D=20";
                c=(HttpsURLConnection)new URL("https://api.telnyx.com"+path).openConnection();
                c.setInstanceFollowRedirects(false);c.setRequestMethod("GET");c.setConnectTimeout(15000);c.setReadTimeout(20000);
                c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json");
                int http=c.getResponseCode();
                if(http!=200)throw new IOException("HTTP "+http);
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                try(InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){
                    if(out.size()+n>1000000)throw new IOException("Resposta muito grande");out.write(buf,0,n);
                }}
                JSONArray data=new JSONObject(out.toString("UTF-8")).getJSONArray("data");
                runOnUiThread(()->finishQuery(data,assigned));
            }catch(Exception e){
                String msg=(e instanceof IOException&&e.getMessage()!=null&&e.getMessage().matches("HTTP [0-9]{3}"))?e.getMessage():"falha de conexão ou resposta inválida";
                runOnUiThread(()->{if(!isFinishing()){status.setText("Não foi possível consultar: "+msg+". Confira a conexão e a conta.");enable();}});
            }finally{if(c!=null)c.disconnect();}
        });
    }
    private void enable(){search.setEnabled(true);owned.setEnabled(true);}
    private void finishQuery(JSONArray data,boolean assigned){
        if(isFinishing()||isDestroyed())return;
        enable();results.removeAllViews();
        int count=0;
        for(int i=0;i<data.length();i++){
            JSONObject item=data.optJSONObject(i);if(item==null)continue;
            String phone=item.optString("phone_number","");if(!phone.matches("\\+[1-9][0-9]{5,14}"))continue;
            LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(16),dp(14),dp(16),dp(14));card.setBackground(bg(Color.WHITE,16));
            add(card,label(phone,23,INK,true),0);
            if(assigned){
                String state=item.optString("status","não informado");
                add(card,label("Atribuído à conta · "+state,14,MUTED,false),4);
                Button copy=button("Copiar número",false);add(card,copy,10);copy.setOnClickListener(v->{
                    ((ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Número",phone));
                    Toast.makeText(this,"Copiado",Toast.LENGTH_SHORT).show();
                });
            }else{
                add(card,label("Disponível no catálogo · NÃO ativado",14,MUTED,false),4);
                JSONObject cost=item.optJSONObject("cost_information");
                if(cost!=null)add(card,label("Mensal: "+cost.optString("monthly_cost","—")+" "+cost.optString("currency","")+" | Inicial: "+cost.optString("upfront_cost","—"),14,MUTED,false),5);
                else add(card,label("Preço não informado pela operadora.",14,MUTED,false),5);
            }
            add(results,card,10);count++;
        }
        status.setText(count==0?"Nenhum número retornado.":count+" número(s) na página · "+(assigned?"atribuídos":"não ativados"));
    }
    @Override protected void onDestroy(){key.setText("");worker.shutdownNow();super.onDestroy();}
}
