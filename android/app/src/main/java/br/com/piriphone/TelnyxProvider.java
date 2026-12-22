package br.com.piriphone;

import org.json.*;
import java.io.*;
import java.math.BigDecimal;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

/** Native HTTPS adapter for the official Telnyx v2 API; see android/README.md. */
final class TelnyxProvider {
    private final String token;
    TelnyxProvider(String token) {
        if(token.isEmpty() || token.contains("\n") || token.contains("\r")) throw new IllegalArgumentException("Chave inválida");
        this.token=token;
    }
    JSONArray available(String country) throws Exception {
        if(!country.matches("[A-Z]{2}")) throw new IllegalArgumentException("País inválido");
        return request("/available_phone_numbers?filter%5Bcountry_code%5D="+country+"&filter%5Blimit%5D=20",null).getJSONArray("data");
    }
    JSONArray assigned() throws Exception {
        return request("/phone_numbers?page%5Bsize%5D=50",null).getJSONArray("data");
    }
    static boolean zeroQuoted(JSONObject item) {
        JSONObject c=item.optJSONObject("cost_information");
        if(c==null||!c.optString("currency","").matches("[A-Z]{3}"))return false;
        try {
            return new BigDecimal(c.getString("monthly_cost")).compareTo(BigDecimal.ZERO)==0
                && new BigDecimal(c.getString("upfront_cost")).compareTo(BigDecimal.ZERO)==0;
        } catch(Exception e){return false;}
    }
    JSONObject requestZeroPriceNumber(String phone,String country,String currency) throws Exception {
        if(!phone.matches("\\+[1-9][0-9]{5,14}"))throw new IllegalArgumentException("Número inválido");
        JSONArray fresh=available(country);boolean confirmed=false;
        for(int i=0;i<fresh.length();i++){
            JSONObject item=fresh.optJSONObject(i);
            if(item!=null&&phone.equals(item.optString("phone_number"))&&zeroQuoted(item)
                &&currency.equals(item.getJSONObject("cost_information").getString("currency"))) confirmed=true;
        }
        if(!confirmed)throw new IllegalStateException("Preço zero ou disponibilidade não confirmados; nenhum pedido enviado.");
        JSONArray list=new JSONArray().put(new JSONObject().put("phone_number",phone));
        JSONObject body=new JSONObject().put("phone_numbers",list);
        // Single explicit order only; never automatically retry a POST.
        return request("/number_orders",body).getJSONObject("data");
    }
    private JSONObject request(String path,JSONObject body) throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://api.telnyx.com/v2"+path).openConnection();
        try {
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);
            c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json");
            if(body==null)c.setRequestMethod("GET");
            else{
                c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
                c.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int http=c.getResponseCode();if(http<200||http>=300)throw new IOException("HTTP "+http);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){if(out.size()+n>1000000)throw new IOException("Resposta excedeu limite");out.write(buf,0,n);}
            }
            return new JSONObject(out.toString("UTF-8"));
        }finally{c.disconnect();}
    }
}
