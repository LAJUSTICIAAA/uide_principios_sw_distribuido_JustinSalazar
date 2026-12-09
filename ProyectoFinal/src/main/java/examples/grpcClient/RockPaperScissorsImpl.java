package example.grpcclient;

import com.google.protobuf.Empty;
import io.grpc.stub.StreamObserver;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import service.LeaderboardEntry;
import service.LeaderboardRes;
import service.PlayReq;
import service.PlayRes;
import service.RockPaperScissorsGrpc;

class RockPaperScissorsImpl extends RockPaperScissorsGrpc.RockPaperScissorsImplBase {

  private static class Stats {
    int wins;
    int lost;
  }

  private final String nodeTag;
  private final Map<String, Stats> scores = new ConcurrentHashMap<>();

  RockPaperScissorsImpl() {
    this("node");
  }

  RockPaperScissorsImpl(String nodeTag) {
    this.nodeTag = nodeTag;
  }

  @Override
  public void play(PlayReq req, StreamObserver<PlayRes> responseObserver) {
    String player = req.getName() == null ? "" : req.getName().trim();
    if (player.isEmpty()) {
      PlayRes errorRes = PlayRes.newBuilder()
          .setIsSuccess(false)
          .setWin(false)
          .setError("El nombre del jugador no puede estar vacio.")
          .build();
      responseObserver.onNext(errorRes);
      responseObserver.onCompleted();
      return;
    }

    PlayReq.Played userMove = req.getPlay();
    if (userMove == PlayReq.Played.UNRECOGNIZED) {
      PlayRes errorRes = PlayRes.newBuilder()
          .setIsSuccess(false)
          .setWin(false)
          .setError("Jugada invalida. Usa ROCK, PAPER o SCISSORS.")
          .build();
      responseObserver.onNext(errorRes);
      responseObserver.onCompleted();
      return;
    }

    PlayReq.Played[] moves = { PlayReq.Played.ROCK, PlayReq.Played.PAPER, PlayReq.Played.SCISSORS };
    PlayReq.Played serverMove = moves[ThreadLocalRandom.current().nextInt(moves.length)];

    Stats stats = scores.computeIfAbsent(player, k -> new Stats());
    boolean win = false;
    String message;

    // Actualizamos el marcador de forma sincronizada por jugador
    synchronized (stats) {
      if (userMove == serverMove) {
        message = "Empate: ambos eligieron " + moveToText(userMove) + ".";
      } else if (beats(userMove, serverMove)) {
        win = true;
        stats.wins++;
        message = "Ganaste: jugaste " + moveToText(userMove)
            + " y el servidor eligio " + moveToText(serverMove) + ".";
      } else {
        stats.lost++;
        message = "Perdiste: jugaste " + moveToText(userMove)
            + " y el servidor eligio " + moveToText(serverMove) + ".";
      }
    }

    System.out.println("[" + nodeTag + "] [RPS/play] Jugador=" + player
        + " | Jugada=" + userMove + " | Servidor=" + serverMove);

    PlayRes response = PlayRes.newBuilder()
        .setIsSuccess(true)
        .setWin(win)
        .setMessage(message)
        .build();
    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void leaderboard(Empty req, StreamObserver<LeaderboardRes> responseObserver) {
    List<LeaderboardEntry> snapshot = new ArrayList<>();
    for (Map.Entry<String, Stats> entry : scores.entrySet()) {
      Stats stats = entry.getValue();
      int wins;
      int lost;
      synchronized (stats) {
        wins = stats.wins;
        lost = stats.lost;
      }
      snapshot.add(LeaderboardEntry.newBuilder()
          .setName(entry.getKey())
          .setWins(wins)
          .setLost(lost)
          .build());
    }

    // Ordenamos por mayor cantidad de victorias, luego menos derrotas y nombre
    snapshot.sort(Comparator.comparingInt(LeaderboardEntry::getWins).reversed()
        .thenComparingInt(LeaderboardEntry::getLost)
        .thenComparing(LeaderboardEntry::getName));

    LeaderboardRes.Builder response = LeaderboardRes.newBuilder().setIsSuccess(true);
    int rank = 1;
    for (LeaderboardEntry item : snapshot) {
      response.addLeaderboard(item.toBuilder().setRank(rank++).build());
    }

    System.out.println("[" + nodeTag + "] [RPS/leaderboard] Consulta (" + snapshot.size() + " jugadores)");
    responseObserver.onNext(response.build());
    responseObserver.onCompleted();
  }

  private boolean beats(PlayReq.Played a, PlayReq.Played b) {
    return (a == PlayReq.Played.ROCK && b == PlayReq.Played.SCISSORS)
        || (a == PlayReq.Played.PAPER && b == PlayReq.Played.ROCK)
        || (a == PlayReq.Played.SCISSORS && b == PlayReq.Played.PAPER);
  }

  private String moveToText(PlayReq.Played move) {
    switch (move) {
      case ROCK:
        return "Piedra";
      case PAPER:
        return "Papel";
      case SCISSORS:
        return "Tijera";
      default:
        return "Desconocido";
    }
  }
}
