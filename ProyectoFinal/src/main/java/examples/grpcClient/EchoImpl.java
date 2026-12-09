package example.grpcclient;

import io.grpc.stub.StreamObserver;
import service.*;

// ###### THE INTERESTING PART #####
// Implementing the Echo service
class EchoImpl extends EchoGrpc.EchoImplBase {

    private final String nodeTag;

    EchoImpl() {
        this("node");
    }

    EchoImpl(String nodeTag) {
        this.nodeTag = nodeTag;
    }

    @Override
    public void parrot(ClientRequest req, StreamObserver<ServerResponse> responseObserver) {
        System.out.println("[" + nodeTag + "] [Echo/parrot] Mensaje: " + req.getMessage());
        ServerResponse response = ServerResponse.newBuilder().setMessage(req.getMessage()).build();
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
}