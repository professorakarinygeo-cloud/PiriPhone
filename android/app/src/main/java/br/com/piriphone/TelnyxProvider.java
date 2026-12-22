package br.com.piriphone;

import org.json.*;
import java.io.*;
import java.math.BigDecimal;
import com.telnyx.sdk.client.TelnyxClient;
import com.telnyx.sdk.client.okhttp.TelnyxOkHttpClient;
import com.telnyx.sdk.core.http.HttpResponse;
import com.telnyx.sdk.errors.TelnyxServiceException;
import com.telnyx.sdk.models.availablephonenumbers.AvailablePhoneNumberListParams;
import com.telnyx.sdk.models.phonenumbers.PhoneNumberListParams;
import com.telnyx.sdk.models.numberorders.NumberOrderCreateParams;

/** Adapter backed by the official Telnyx Java SDK. */
final class TelnyxProvider {
    private final TelnyxClient client;
    TelnyxProvider(String token) {
        if(token.isEmpty() || token.contains("\n") || token.contains("\r")) throw new IllegalArgumentException("Chave inválida");
        this.client=TelnyxOkHttpClient.builder().apiKey(token).maxRetries(0).build();
    }
    JSONArray available(String country) throws Exception {
        if(!country.matches("[A-Z]{2}")) throw new IllegalArgumentException("País inválido");
        AvailablePhoneNumberListParams params=AvailablePhoneNumberListParams.builder()
            .filter(AvailablePhoneNumberListParams.Filter.builder().countryCode(country).limit(20L).build()).build();
        try{return json(client.availablePhoneNumbers().withRawResponse().list(params)).getJSONArray("data");}
        catch(TelnyxServiceException e){throw new IOException("HTTP "+e.statusCode());}
    }
    JSONArray assigned() throws Exception {
        try{return json(client.phoneNumbers().withRawResponse().list(PhoneNumberListParams.builder().pageSize(50L).build())).getJSONArray("data");}
        catch(TelnyxServiceException e){throw new IOException("HTTP "+e.statusCode());}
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
        NumberOrderCreateParams body=NumberOrderCreateParams.builder()
            .addPhoneNumber(NumberOrderCreateParams.PhoneNumber.builder().phoneNumber(phone).build()).build();
        // Exactly one confirmed request. SDK retries are disabled; no automatic re-order.
        try{return json(client.numberOrders().withRawResponse().create(body)).getJSONObject("data");}
        catch(TelnyxServiceException e){throw new IOException("HTTP "+e.statusCode());}
    }
    private JSONObject json(HttpResponse response) throws Exception {
        try(HttpResponse res=response;InputStream in=res.body()){
            if(res.statusCode()<200||res.statusCode()>=300)throw new IOException("HTTP "+res.statusCode());
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>1000000)throw new IOException("Resposta excedeu limite");out.write(buf,0,n);}
            return new JSONObject(out.toString("UTF-8"));
        }
    }
}
