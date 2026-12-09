package example.grpcclient;

import io.grpc.stub.StreamObserver;
import java.util.Stack;
import service.*;

class JokeImpl extends JokeGrpc.JokeImplBase {

    private final String nodeTag;
    private final Stack<String> jokes = new Stack<>();

    public JokeImpl() {
        this("node");
    }

    public JokeImpl(String nodeTag) {
        super();
        this.nodeTag = nodeTag;
        // Se cargan en orden inverso para que al hacer pop salgan en el orden definido
        jokes.add("— Mamá, mamá, los espaguetis se están pegando. — Déjalos que se maten.");
        jokes.add("¿Qué hace una abeja en el gimnasio? — Zumba.");
        jokes.add("¿Cómo se llama el primo vegano de Bruce Lee? — Broco Lee.");
        jokes.add("¿Cuál animal puede saltar más alto que una casa? — Cualquiera, porque las casas no saltan.");
        jokes.add("— Doctor, soy asmático, ¿es grave? — No, amigo, es esdrújula.");
        jokes.add("— Cariño, creo que estás obsesionado con el fútbol y me haces falta. — ¡¿Qué falta?! ¡¿Qué falta?! ¡Si no te he tocado!");
        jokes.add("— ¿Tienes WiFi? — Sí. — ¿Y cuál es la clave? — Tener dinero y pagarlo.");
        jokes.add("— Soy una persona muy saludable. — ¿Haces mucho deporte y comes sano? — No, es que la gente me saluda por la calle y yo les devuelvo el saludo.");
        jokes.add("¿Cuál es el colmo de un libro? — Que en otoño se le caigan las hojas.");
        jokes.add("¿Cuál es el café más peligroso del mundo? — El ex-preso.");
        jokes.add("¿Por qué lloraba el libro de matemáticas? — Porque tenía muchos problemas.");
        jokes.add("¿Qué hace un pez? — ¡Nada!");
        jokes.add("¿Cómo se despiden los químicos? — Ácido un placer.");
    }

    @Override
    public synchronized void getJoke(JokeReq req, StreamObserver<JokeRes> responseObserver) {
        System.out.println("[" + nodeTag + "] [Joke/getJoke] Solicitados: " + req.getNumber());
        JokeRes.Builder response = JokeRes.newBuilder();
        for (int i = 0; i < req.getNumber(); i++) {
            if (!jokes.empty()) {
                response.addJoke(jokes.pop());
            } else {
                response.addJoke("Ya me quedé sin chistes... ¡agrega uno nuevo!");
                break;
            }
        }
        responseObserver.onNext(response.build());
        responseObserver.onCompleted();
    }

    @Override
    public synchronized void setJoke(JokeSetReq req, StreamObserver<JokeSetRes> responseObserver) {
        System.out.println("[" + nodeTag + "] [Joke/setJoke] Nuevo chiste recibido.");
        jokes.add(req.getJoke());
        JokeSetRes resp = JokeSetRes.newBuilder().setOk(true).build();
        responseObserver.onNext(resp);
        responseObserver.onCompleted();
    }
}
