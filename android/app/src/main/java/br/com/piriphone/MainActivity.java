package br.com.piriphone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.concurrent.*;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;

public class MainActivity extends Activity {
    private static final int DARK=0xff080B19, PANEL=0xff111A2E, TEXT=0xffF0F8FF, CYAN=0xff55F5DD, VIOLET=0xffA78BFA, MUTED=0xffA6B5D1, LINE=0xff293B55;
    private LinearLayout root, results;
    private EditText key;
    private Spinner country;
    private TextView status, countView, connection;
    private Button search, owned, infobipRefresh, infobipSearch;
    private Spinner infobipCountry;
    private EditText infobipToken;
    private LinearLayout infobipResults;
    private TextView infobipStatus;
    private int infobipGeneration=0;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final String[] names={"Brasil (+55)","Estados Unidos (+1)","Canadá (+1)","Reino Unido (+44)","Portugal (+351)","Alemanha (+49)","França (+33)","Espanha (+34)","México (+52)","Austrália (+61)","Japão (+81)","Índia (+91)"};
    private final String[] codes={"BR","US","CA","GB","PT","DE","FR","ES","MX","AU","JP","IN"};
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return t;
    }
    private GradientDrawable surface(int color,int radius,int stroke){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(1),stroke);return g;
    }
    private GradientDrawable gradient(int a,int b,int r){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});g.setCornerRadius(dp(r));return g;
    }
    private void add(LinearLayout parent,View v,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(v,p);
    }
    private LinearLayout panel(){
        LinearLayout p=new LinearLayout(this);p.setOrientation(1);p.setPadding(dp(18),dp(18),dp(18),dp(18));p.setBackground(surface(PANEL,20,LINE));return p;
    }
    private TextView caps(String text,int color){TextView t=label(text,12,color,true);t.setLetterSpacing(.14f);return t;}
    private Button button(String text,boolean primary){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(15);b.setMinHeight(dp(52));b.setTypeface(Typeface.create("sans-serif-medium",0));b.setTextColor(primary?DARK:CYAN);
        b.setBackground(primary?gradient(CYAN,0xff8CB5FF,13):surface(0xff14283A,13,0xff355768));return b;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(DARK);getWindow().setNavigationBarColor(DARK);
        getWindow().getDecorView().setSystemUiVisibility(0);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setBackgroundColor(DARK);
        root=new LinearLayout(this);root.setOrientation(1);root.setBackground(gradient(DARK,0xff101129,0));
        root.setPadding(dp(20),dp(24),dp(20),dp(28));
        root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(dp(20),dp(24)+insets.getSystemWindowInsetTop(),dp(20),dp(28)+insets.getSystemWindowInsetBottom());return insets.consumeSystemWindowInsets();});
        scroll.addView(root);setContentView(scroll);
        LinearLayout header=new LinearLayout(this);header.setOrientation(0);header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.piriphone_logo);mark.setScaleType(ImageView.ScaleType.FIT_CENTER);mark.setContentDescription("Logo PiriPhone");header.addView(mark,new LinearLayout.LayoutParams(dp(56),dp(56)));
        LinearLayout brand=new LinearLayout(this);brand.setOrientation(1);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);bp.leftMargin=dp(12);header.addView(brand,bp);
        add(brand,label("PiriPhone",25,TEXT,true),0);connection=caps("●  DESCONECTADO",MUTED);add(brand,connection,2);add(root,header,0);
        LinearLayout hero=panel();hero.setBackground(gradient(0xff182A44,0xff261C42,22));
        add(hero,caps("REDE TELEFÔNICA",CYAN),0);
        TextView headline=label("Seu próximo\nnúmero.",36,TEXT,true);headline.setLetterSpacing(-.035f);add(hero,headline,9);
        add(hero,label("Solicite automaticamente um número disponível da operadora e gerencie sua conta.",15,MUTED,false),8);
        Radar radar=new Radar(this);hero.addView(radar,new LinearLayout.LayoutParams(-1,dp(148)));
        add(root,hero,24);
        Button voice=button("Ligações reais · Abrir discador",true);add(root,voice,14);
        voice.setOnClickListener(v->startActivity(new Intent(this,VoiceActivity.class)));
        LinearLayout infobipPanel=panel();add(root,infobipPanel,16);
        add(infobipPanel,caps("CONEXÃO · INFOBIP",VIOLET),0);
        add(infobipPanel,label("Números Infobip",23,TEXT,true),6);
        infobipToken=new EditText(this);
        infobipToken.setHint("Chave privada do PiriPhone");
        infobipToken.setSingleLine(true);infobipToken.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        infobipToken.setSaveEnabled(false);infobipToken.setTextColor(TEXT);infobipToken.setHintTextColor(MUTED);
        infobipToken.setPadding(dp(13),dp(13),dp(13),dp(13));infobipToken.setBackground(surface(DARK,12,LINE));
        add(infobipPanel,infobipToken,12);
        add(infobipPanel,label("País",14,MUTED,true),12);
        infobipCountry=new Spinner(this);
        ArrayAdapter<String> ibAdapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names){
            @Override public View getView(int position,View convertView,android.view.ViewGroup parent){
                TextView t=label(getItem(position),16,TEXT,false);t.setPadding(dp(6),dp(12),dp(6),dp(12));return t;
            }
        };
        infobipCountry.setAdapter(ibAdapter);infobipCountry.setBackground(surface(DARK,12,LINE));add(infobipPanel,infobipCountry,6);
        infobipSearch=button("Buscar novos números Infobip",true);add(infobipPanel,infobipSearch,12);
        infobipSearch.setOnClickListener(v->queryInfobip("available",null));
        infobipRefresh=button("Consultar meus números",false);add(infobipPanel,infobipRefresh,12);
        infobipRefresh.setOnClickListener(v->queryInfobip("owned",null));
        Button infobipLock=button("Bloquear consulta",false);add(infobipPanel,infobipLock,8);
        infobipLock.setOnClickListener(v->{infobipGeneration++;infobipToken.setText("");infobipToken.setEnabled(true);infobipRefresh.setEnabled(true);infobipSearch.setEnabled(true);infobipCountry.setEnabled(true);infobipResults.removeAllViews();infobipStatus.setText("Painel bloqueado.");});
        infobipStatus=label("Busque números disponíveis ou consulte os já atribuídos à conta.",14,MUTED,false);add(infobipPanel,infobipStatus,12);
        infobipResults=new LinearLayout(this);infobipResults.setOrientation(1);add(infobipPanel,infobipResults,4);
        LinearLayout p=panel();add(root,p,16);
        add(p,caps("CONEXÃO · TELNYX",VIOLET),0);
        add(p,label("Operadora",23,TEXT,true),6);
        key=new EditText(this);key.setHint("Chave privada da sua conta");key.setSingleLine(true);key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);key.setSaveEnabled(false);key.setTextColor(TEXT);key.setHintTextColor(MUTED);
        key.setPadding(dp(13),dp(13),dp(13),dp(13));key.setBackground(surface(DARK,12,LINE));add(p,key,14);
        add(p,label("País",14,MUTED,true),16);
        country=new Spinner(this);country.setMinimumHeight(dp(48));country.setPadding(dp(10),0,dp(10),0);country.setBackground(surface(DARK,12,LINE));
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names){
            @Override public View getView(int position,View convertView,android.view.ViewGroup parent){
                TextView t=label(getItem(position),16,TEXT,false);t.setPadding(dp(6),dp(12),dp(6),dp(12));return t;
            }
        };country.setAdapter(adapter);add(p,country,7);
        search=button("Gerar número real  →",true);add(p,search,16);search.setOnClickListener(v->query(false));
        owned=button("Meus números atribuídos",false);add(p,owned,9);owned.setOnClickListener(v->query(true));
        LinearLayout resultHeader=new LinearLayout(this);resultHeader.setGravity(Gravity.CENTER_VERTICAL);resultHeader.setOrientation(0);
        TextView resultTitle=label("Resultados",23,TEXT,true);resultHeader.addView(resultTitle,new LinearLayout.LayoutParams(0,-2,1));
        countView=label("0",26,CYAN,true);resultHeader.addView(countView);add(root,resultHeader,24);
        status=label("Escolha um país para solicitar uma opção sem tarifa anunciada.",14,MUTED,false);add(root,status,6);
        results=new LinearLayout(this);results.setOrientation(1);add(root,results,4);
        LinearLayout local=panel();add(root,local,20);
        add(local,caps("OFFLINE · TESTES",VIOLET),0);add(local,label("Ramais internos",22,TEXT,true),6);
        add(local,label("Somente identificadores locais; não recebem SMS ou ligações.",14,MUTED,false),5);
        TextView extension=label("—",36,CYAN,true);extension.setTypeface(Typeface.MONOSPACE);add(local,extension,10);
        Button generate=button("Gerar ramal de teste",false);add(local,generate,8);
        generate.setOnClickListener(v->{android.content.SharedPreferences prefs=getSharedPreferences("local",MODE_PRIVATE);int n=prefs.getInt("next",1000);if(n>9999){extension.setText("Limite atingido");return;}prefs.edit().putInt("next",n+1).apply();extension.setText(""+n);});
    }
    private JSONObject fetchInfobip(String accessToken,JSONObject payload) throws Exception {
        URL url=new URL("https://piriphone.vercel.app/api/infobip");
        HttpsURLConnection con=(HttpsURLConnection)url.openConnection();
        try {
            con.setRequestMethod("POST");con.setUseCaches(false);con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(12000);con.setReadTimeout(20000);
            con.setRequestProperty("Authorization","Bearer "+accessToken);
            con.setRequestProperty("Accept","application/json");
            con.setRequestProperty("Cache-Control","no-store");
            con.setRequestProperty("Content-Type","application/json");
            byte[] body=payload.toString().getBytes(StandardCharsets.UTF_8);
            con.setDoOutput(true);con.setFixedLengthStreamingMode(body.length);
            try(java.io.OutputStream out=con.getOutputStream()){out.write(body);}
            int http=con.getResponseCode();
            if(http==401)throw new IllegalStateException("Chave privada do PiriPhone inválida.");
            if(http==403)throw new IllegalStateException("Acesso não autorizado ou solicitação não habilitada pelo titular.");
            if(http==409)throw new IllegalStateException("Disponibilidade ou tarifa alterada. Nenhum pedido enviado.");
            if(http==503)throw new IllegalStateException("Integração Infobip não configurada no servidor.");
            if(http==429)throw new IllegalStateException("Limite de consultas atingido. Tente mais tarde.");
            if(http!=200)throw new IllegalStateException("Falha na consulta Infobip (HTTP "+http+").");
            try(InputStream in=con.getInputStream();ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
                byte[] bytes=new byte[4096];int length;
                while((length=in.read(bytes))!=-1){
                    if(buffer.size()+length>262144)throw new IllegalStateException("Resposta maior que o esperado.");
                    buffer.write(bytes,0,length);
                }
                JSONObject data=new JSONObject(new String(buffer.toByteArray(),StandardCharsets.UTF_8));
                if(data.optJSONArray("numbers")==null)throw new IllegalStateException("Resposta inválida do servidor.");
                return data;
            }
        } finally {con.disconnect();}
    }
    private void queryInfobip(String action,String selectedNumber){
        final String selectedCountry=codes[infobipCountry.getSelectedItemPosition()];
        final String accessToken=infobipToken.getText().toString().trim();
        if(accessToken.length()<24||accessToken.length()>2048||!accessToken.matches("[!-~]+")){
            infobipStatus.setText("Informe a chave privada de acesso ao PiriPhone (não é a chave da Infobip).");return;
        }
        final int run=++infobipGeneration;
        infobipRefresh.setEnabled(false);infobipToken.setEnabled(false);infobipSearch.setEnabled(false);infobipCountry.setEnabled(false);
        infobipResults.removeAllViews();infobipStatus.setText("Consultando a Infobip…");
        worker.execute(()->{
            try {
                JSONObject payload=new JSONObject();payload.put("action",action);payload.put("country",selectedCountry);
                if("request".equals(action)){payload.put("number",selectedNumber);payload.put("confirm",true);}
                JSONObject data=fetchInfobip(accessToken,payload);
                runOnUiThread(()->{if(live()&&run==infobipGeneration){
                    infobipRefresh.setEnabled(true);infobipToken.setEnabled(true);infobipSearch.setEnabled(true);infobipCountry.setEnabled(true);
                    JSONArray numbers=data.optJSONArray("numbers");
                    int count=0;
                    for(int i=0;i<numbers.length();i++){
                        JSONObject item=numbers.optJSONObject(i);if(item==null)continue;
                        final String phone=item.optString("number","");
                        if(!phone.matches("\\+[1-9][0-9]{5,14}"))continue;
                        LinearLayout card=panel();
                        add(card,caps("available".equals(action)?"DISPONÍVEL · NÃO ATIVADO":"request".equals(action)?"PEDIDO REGISTRADO":"ATRIBUÍDO À CONTA",CYAN),0);
                        TextView number=label(phone,25,TEXT,true);number.setTypeface(Typeface.MONOSPACE);add(card,number,6);
                        String state=item.isNull("status")?"não informado":item.optString("status","não informado");
                        add(card,label("Status: "+state,14,MUTED,false),4);
                        if("available".equals(action)){
                            JSONObject price=item.optJSONObject("price");
                            String currency=price==null?"":price.optString("currency","");
                            add(card,label("Taxa inicial: "+ibPrice(price,"setup",currency)+" · Primeiro mês: "+ibPrice(price,"initialMonth",currency)+" · Mensal: "+ibPrice(price,"monthly",currency),14,MUTED,false),5);
                            Button request=button("Solicitar número",true);add(card,request,8);
                            request.setEnabled(item.optBoolean("requestable",false));
                            if(!request.isEnabled())add(card,label("Solicitação não habilitada ou tarifa zero não confirmada.",13,MUTED,false),4);
                            request.setOnClickListener(v->{if(run!=infobipGeneration)return;
                                new AlertDialog.Builder(this).setTitle("Solicitar número dedicado?")
                                .setMessage("Somente o titular autorizado pode confirmar. A cotação informa taxa inicial e mensal zero; tráfego e impostos podem custar. O pedido pode exigir documentação. Confirma?")
                                .setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(d,w)->{if(run==infobipGeneration&&selectedCountry.equals(codes[infobipCountry.getSelectedItemPosition()]))queryInfobip("request",phone);}).show();
                            });
                        } else {
                        Button copy=button("Copiar número",false);add(card,copy,8);
                        copy.setOnClickListener(v->{
                            ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
                            if(clipboard!=null){clipboard.setPrimaryClip(ClipData.newPlainText("Número",phone));Toast.makeText(this,"Número copiado",Toast.LENGTH_SHORT).show();}
                        });
                        }
                        add(infobipResults,card,9);count++;
                    }
                    infobipStatus.setText("request".equals(action)?"Pedido recebido. Consulte Meus números para verificar a atribuição.":count==0?"Nenhum número encontrado.":count+" número(s) retornado(s)"+(data.optBoolean("more")?" · primeira página.":"."));
                }});
            } catch(Exception e){
                final String message=e instanceof IllegalStateException?e.getMessage():"Não foi possível consultar. Verifique a conexão.";
                runOnUiThread(()->{if(live()&&run==infobipGeneration){infobipRefresh.setEnabled(true);infobipToken.setEnabled(true);infobipSearch.setEnabled(true);infobipCountry.setEnabled(true);infobipStatus.setText(message);}});
            }
        });
    }
    private String ibPrice(JSONObject p,String key,String currency){return p==null||p.isNull(key)?"Não informado":p.optString(key)+" "+currency;}
    private class Radar extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);Radar(Context context){super(context);setContentDescription("Ilustração de rede digital");}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)*.79f;
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(0x5555F5DD);
            for(int i=1;i<=4;i++)canvas.drawCircle(cx,cy,r*i/4,paint);
            canvas.drawLine(cx-r,cy,cx+r,cy,paint);canvas.drawLine(cx,cy-r,cx,cy+r,paint);
            paint.setColor(CYAN);paint.setStrokeWidth(dp(2));canvas.drawArc(cx-r,cy-r,cx+r,cy+r,-100,76,false,paint);
            paint.setColor(VIOLET);canvas.drawArc(cx-r*.72f,cy-r*.72f,cx+r*.72f,cy+r*.72f,10,84,false,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(0x4455F5DD);canvas.drawCircle(cx,cy,dp(15),paint);paint.setColor(CYAN);canvas.drawCircle(cx,cy,dp(7),paint);
            canvas.drawCircle(cx+r*.72f,cy-r*.48f,dp(4),paint);paint.setColor(VIOLET);canvas.drawCircle(cx-r*.65f,cy+r*.30f,dp(4),paint);
        }
    }
    private String token(){return key.getText().toString().trim();}
    private void busy(boolean active){search.setEnabled(!active);owned.setEnabled(!active);country.setEnabled(!active);key.setEnabled(!active);}
    private boolean live(){return !isFinishing()&&!isDestroyed();}
    private void query(boolean assigned){
        final TelnyxProvider provider;
        try{provider=new TelnyxProvider(token());}catch(Exception e){status.setText("Informe a chave privada de uma conta autorizada.");return;}
        String code=codes[country.getSelectedItemPosition()];
        busy(true);results.removeAllViews();countView.setText("—");status.setText("Consultando a operadora…");connection.setText("●  CONECTANDO");
        worker.execute(()->{try{
            JSONArray data=assigned?provider.assigned():provider.available(code);
            if(assigned){runOnUiThread(()->{if(live())showResults(data,true,code);});}
            else{
                JSONObject selected=null;
                for(int i=0;i<data.length();i++){
                    JSONObject item=data.optJSONObject(i);
                    if(item!=null && TelnyxProvider.zeroQuoted(item) && item.optString("phone_number").matches("\\+[1-9][0-9]{5,14}")){selected=item;break;}
                }
                final JSONObject candidate=selected;
                runOnUiThread(()->{if(live()){
                    busy(false);connection.setText("●  CONECTADO");connection.setTextColor(CYAN);
                    countView.setText(candidate==null?"0":"1");
                    if(candidate==null){status.setText("Nenhum número com tarifa inicial e mensal zero encontrado. Nenhum pedido enviado.");return;}
                    String number=candidate.optString("phone_number");
                    String currency=candidate.optJSONObject("cost_information").optString("currency");
                    status.setText("Uma opção encontrada. Confirme a solicitação abaixo.");
                    confirm(number,code,currency);
                }});
            }
        }catch(Exception e){runOnUiThread(()->{if(live()){busy(false);connection.setText("●  SEM CONEXÃO");status.setText("Não foi possível consultar: "+safeMessage(e));}});}});
    }
    private String safeMessage(Exception e){String m=e.getMessage();return m!=null&&m.matches("HTTP [0-9]{3}")?m:"Verifique conexão, conta e permissões.";}
    private void showResults(JSONArray data,boolean assigned,String code){
        busy(false);connection.setText("●  CONECTADO");connection.setTextColor(CYAN);results.removeAllViews();int count=0;
        for(int i=0;i<data.length();i++){
            JSONObject item=data.optJSONObject(i);if(item==null)continue;
            String phone=item.optString("phone_number","");
            if(!phone.matches("\\+[1-9][0-9]{5,14}"))continue;
            LinearLayout card=panel();add(card,caps(assigned?"ATRIBUÍDO À CONTA":"CATÁLOGO · NÃO ATIVADO",assigned?CYAN:VIOLET),0);
            TextView number=label(phone,25,TEXT,true);number.setTypeface(Typeface.MONOSPACE);add(card,number,8);
            if(assigned){
                add(card,label("Status da operadora: "+item.optString("status","não informado"),14,MUTED,false),4);
                Button copy=button("Copiar número",false);add(card,copy,12);copy.setOnClickListener(v->{((ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Número",phone));Toast.makeText(this,"Número copiado",Toast.LENGTH_SHORT).show();});
            }else{
                JSONObject cost=item.optJSONObject("cost_information");
                if(cost!=null)add(card,label("Inicial: "+cost.optString("upfront_cost","—")+" "+cost.optString("currency","")+" · Mensal: "+cost.optString("monthly_cost","—")+" "+cost.optString("currency",""),14,MUTED,false),6);
                else add(card,label("Preço não informado pela operadora.",14,MUTED,false),6);
                if(TelnyxProvider.zeroQuoted(item)){
                    String currency=cost.optString("currency");
                    Button activate=button("Solicitar número",true);add(card,activate,12);
                    activate.setOnClickListener(v->confirm(phone,code,currency));
                }else add(card,label("Ativação indisponível no modo sem tarifa anunciada.",13,MUTED,false),8);
            }
            add(results,card,10);count++;
        }
        countView.setText(""+count);status.setText(count==0?"Nenhum número retornado.":assigned?"Números atribuídos retornados na consulta.":"Disponíveis para consulta; apenas tarifas inicial e mensal zeradas permitem solicitar.");
    }
    private void confirm(String phone,String countryCode,String currency){
        if(token().isEmpty()){status.setText("Informe a chave da conta.");return;}
        new AlertDialog.Builder(this)
            .setTitle("Solicitar "+phone+"?")
            .setMessage("A operadora informou tarifa inicial e mensal zero ("+currency+"). A disponibilidade e os valores serão verificados novamente. Impostos, tráfego e outros serviços podem gerar cobrança. Somente o titular autorizado deve confirmar. O pedido pode exigir documentação e não ativa SMS automaticamente.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Confirmar pedido",(d,w)->order(phone,countryCode,currency)).show();
    }
    private void order(String phone,String code,String currency){
        final TelnyxProvider provider;try{provider=new TelnyxProvider(token());}catch(Exception e){status.setText("Chave inválida.");return;}
        busy(true);results.removeAllViews();countView.setText("—");status.setText("Revalidando preço e enviando pedido único…");
        worker.execute(()->{try{
            JSONObject reply=provider.requestZeroPriceNumber(phone,code,currency);
            String state=reply.optString("status","não informado"),id=reply.optString("id","não informado");
            runOnUiThread(()->{if(live()){busy(false);status.setText("Pedido registrado · "+state+". ID: "+id+". Consulte Meus números para verificar se foi atribuído.");}});
        }catch(Exception e){runOnUiThread(()->{if(live()){busy(false);status.setText(e instanceof IllegalStateException?e.getMessage():"Não foi possível confirmar o resultado do pedido. Consulte Meus números antes de tentar novamente. "+safeMessage(e));}});}});
    }
    @Override protected void onDestroy(){if(key!=null)key.setText("");if(infobipToken!=null)infobipToken.setText("");infobipGeneration++;worker.shutdownNow();super.onDestroy();}
}
