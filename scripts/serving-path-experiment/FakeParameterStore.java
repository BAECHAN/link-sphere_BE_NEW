import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * serving-path 비교에서 Lambda 대상(head)이 시작할 때 읽는 가짜 Parameter Store다. run.sh가 Lambda 런타임 이미지에서
 * `java FakeParameterStore.java <이름>=<값>...`으로 띄운다. 운영 코드(LambdaParameters)가 실제 AWS SDK로 보내는 요청을 받는다.
 *
 * GetParameters만 답한다. 인자로 받은 이름은 값으로, 모르는 이름은 실제 서비스처럼 InvalidParameters로 돌려준다. 암호를 풀어
 * 달라고(WithDecryption) 하지 않은 요청에는 쓸 수 없는 값을 준다 - 실제 서비스는 그때 암호문을 준다.
 */
public class FakeParameterStore {
    private static final Pattern NAMES = Pattern.compile("\"Names\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL);
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]*)\"");
    private static final Pattern DECRYPT = Pattern.compile("\"WithDecryption\"\\s*:\\s*true");

    public static void main(String[] args) throws IOException {
        Map<String, String> values = new HashMap<>();

        for (String arg : args) {
            int separator = arg.indexOf('=');

            values.put(arg.substring(0, separator), arg.substring(separator + 1));
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);

        server.createContext("/", exchange -> {
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            boolean known = "AmazonSSM.GetParameters".equals(exchange.getRequestHeaders().getFirst("X-Amz-Target"));
            byte[] response =
                (known ? answer(request, values) : "{\"__type\":\"UnknownOperationException\"}").getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().add("Content-Type", "application/x-amz-json-1.1");
            exchange.sendResponseHeaders(known ? 200 : 400, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        System.out.println("listening");
    }

    // 값은 run.sh가 넘기는 더미라 JSON에서 따로 처리할 글자가 없다
    private static String answer(String request, Map<String, String> values) {
        boolean decrypt = DECRYPT.matcher(request).find();
        Matcher names = NAMES.matcher(request);
        List<String> found = new ArrayList<>();
        List<String> invalid = new ArrayList<>();

        if (names.find()) {
            Matcher name = QUOTED.matcher(names.group(1));

            while (name.find()) {
                String value = values.get(name.group(1));

                if (value == null) {
                    invalid.add("\"" + name.group(1) + "\"");
                } else {
                    found.add("{\"Name\":\"" + name.group(1) + "\",\"Type\":\"SecureString\",\"Value\":\""
                        + (decrypt ? value : "not-decrypted") + "\",\"Version\":1}");
                }
            }
        }

        return "{\"InvalidParameters\":[" + String.join(",", invalid) + "],\"Parameters\":[" + String.join(",", found) + "]}";
    }
}
