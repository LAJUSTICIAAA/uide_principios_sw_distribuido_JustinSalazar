package tcp;

import org.json.JSONArray;
import org.json.JSONObject;
import tcp.TriviaUiComponents.AnimatedBadgeLabel;
import tcp.TriviaUiComponents.AnimatedButton;
import tcp.TriviaUiComponents.AudioWaveIndicator;
import tcp.TriviaUiComponents.CelebrationPanel;
import tcp.TriviaUiComponents.CircleBadge;
import tcp.TriviaUiComponents.FadeImagePanel;
import tcp.TriviaUiComponents.FadeLabel;
import tcp.TriviaUiComponents.QuizPillCard;
import tcp.TriviaUiComponents.RoundedCardPanel;
import tcp.TriviaUiComponents.SmoothTimerBar;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;

public class TriviaClient extends JFrame {

    private static final String CARD_LOGIN = "LOGIN";
    private static final String CARD_LOBBY = "LOBBY";
    private static final String CARD_GAME = "GAME";
    private static final String CARD_REVEAL = "REVEAL";
    private static final String CARD_END = "END";

    private final String defaultHost;
    private final int defaultPort;

    private final AudioPlayer audioPlayer = new AudioPlayer();
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel rootCards = new JPanel(cardLayout);

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private volatile boolean intentionalDisconnect = false;
    private String playerName = "";
    private boolean gameTimerRunning = false;
    private boolean timerPausedForReveal = false;
    private boolean showingRevealScreen = false;
    private boolean revealLeadsToGameOver = false;
    private JSONObject pendingGameOver = null;
    private BufferedImage currentRoundImage = null;
    private String lastRevealCharacterAudio = "";

    private JTextField hostField;
    private JTextField portField;
    private JTextField nameField;
    private AnimatedButton connectBtn;
    private JLabel loginStatusLabel;

    private JLabel lobbyWelcomeLabel;
    private DefaultTableModel lobbyTableModel;
    private AnimatedButton startGameBtn;

    private CircleBadge roundCircleBadge;
    private AnimatedBadgeLabel gamePlayerBadge;
    private AnimatedBadgeLabel gameSolvedBadge;
    private AnimatedBadgeLabel gameScoreBadge;
    private AnimatedButton muteBtn;
    private SmoothTimerBar timerBar;
    private RoundedCardPanel imageCard;
    private FadeImagePanel characterImagePanel;
    private RoundedCardPanel clueCard;
    private JLabel clueCountLabel;
    private JPanel cluesListContainer;
    private FadeLabel feedbackLabel;
    private JTextField answerField;
    private AnimatedButton guessBtn;
    private AnimatedButton moreBtn;
    private AnimatedButton nextBtn;

    private CelebrationPanel revealCelebrationPanel;
    private RoundedCardPanel revealHeaderCard;
    private FadeLabel revealTitleLabel;
    private AnimatedBadgeLabel revealPointsBadge;
    private AnimatedBadgeLabel revealProgressBadge;
    private RoundedCardPanel revealShowcaseCard;
    private FadeImagePanel revealImagePanel;
    private FadeLabel revealNameLabel;
    private FadeLabel revealDescLabel;
    private AudioWaveIndicator revealAudioWave;
    private AnimatedButton revealReplayBtn;
    private AnimatedButton revealContinueBtn;

    private CelebrationPanel endCelebrationPanel;
    private RoundedCardPanel endBannerCard;
    private JLabel endTitleLabel;
    private JLabel endSummaryLabel;
    private JLabel endStatsLabel;
    private FadeImagePanel endImagePanel;
    private DefaultTableModel endTableModel;
    private AnimatedButton playAgainYesBtn;
    private AnimatedButton playAgainNoBtn;

    public TriviaClient(String host, int port) {
        super("Justicia Quiz — Trivia de Personajes TCP");
        this.defaultHost = host;
        this.defaultPort = port;

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(980, 680));
        setPreferredSize(new Dimension(1080, 720));
        getContentPane().setBackground(TriviaUiComponents.BG_MAIN);

        rootCards.setBackground(TriviaUiComponents.BG_MAIN);
        rootCards.add(buildLoginPanel(), CARD_LOGIN);
        rootCards.add(buildLobbyPanel(), CARD_LOBBY);
        rootCards.add(buildGamePanel(), CARD_GAME);
        rootCards.add(buildRevealPanel(), CARD_REVEAL);
        rootCards.add(buildEndPanel(), CARD_END);
        setContentPane(rootCards);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdownAndExit();
            }
        });

        pack();
        setLocationRelativeTo(null);
    }

    private JPanel buildLoginPanel() {
        CelebrationPanel outer = new CelebrationPanel(new GridBagLayout());

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setOpaque(false);

        JPanel brandRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        brandRow.setOpaque(false);
        brandRow.add(new CircleBadge("JQ", TriviaUiComponents.ACCENT_CRIMSON, 52));
        JLabel title = new JLabel("JUSTICIA QUIZ");
        title.setFont(TriviaUiComponents.createFont(Font.BOLD, 38));
        title.setForeground(Color.WHITE);
        brandRow.add(title);

        JLabel subtitle = new JLabel("Adivina 3 personajes en 60 segundos", SwingConstants.CENTER);
        subtitle.setFont(TriviaUiComponents.createFont(Font.BOLD, 16));
        subtitle.setForeground(TriviaUiComponents.ACCENT_YELLOW);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        RoundedCardPanel card = new RoundedCardPanel(26, TriviaUiComponents.BG_WHITE);
        card.setBaseBorderColor(new Color(220, 232, 255));
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(28, 36, 28, 36));
        card.setPreferredSize(new Dimension(470, 325));
        card.setMaximumSize(new Dimension(470, 340));

        JPanel serverRow = new JPanel(new GridLayout(1, 2, 12, 0));
        serverRow.setOpaque(false);
        serverRow.setMaximumSize(new Dimension(400, 70));

        hostField = TriviaUiComponents.createStyledTextField(14);
        hostField.setText(defaultHost);
        portField = TriviaUiComponents.createStyledTextField(6);
        portField.setText(String.valueOf(defaultPort));

        serverRow.add(labeledField("Servidor (Host / IP)", hostField, TriviaUiComponents.TEXT_DARK));
        serverRow.add(labeledField("Puerto TCP", portField, TriviaUiComponents.TEXT_DARK));
        card.add(serverRow);
        card.add(Box.createVerticalStrut(14));

        nameField = TriviaUiComponents.createStyledTextField(20);
        JPanel nameBlock = labeledField("Tu nombre de jugador", nameField, TriviaUiComponents.TEXT_DARK);
        nameBlock.setMaximumSize(new Dimension(400, 72));
        card.add(nameBlock);
        card.add(Box.createVerticalStrut(20));

        connectBtn = new AnimatedButton(
                "ENTRAR A JUSTICIA QUIZ",
                TriviaUiComponents.ACCENT_CRIMSON,
                TriviaUiComponents.ACCENT_CRIMSON_HOVER
        );
        connectBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
        connectBtn.setMaximumSize(new Dimension(400, 48));
        connectBtn.setPreferredSize(new Dimension(400, 48));
        connectBtn.addActionListener(e -> connectToServer());
        nameField.addActionListener(e -> connectToServer());

        card.add(connectBtn);
        card.add(Box.createVerticalStrut(14));

        loginStatusLabel = new JLabel("Listo para conectar a " + defaultHost + ":" + defaultPort, SwingConstants.CENTER);
        loginStatusLabel.setFont(TriviaUiComponents.FONT_BOLD);
        loginStatusLabel.setForeground(new Color(71, 85, 105));
        loginStatusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(loginStatusLabel);

        stack.add(brandRow);
        stack.add(Box.createVerticalStrut(6));
        stack.add(subtitle);
        stack.add(Box.createVerticalStrut(22));
        stack.add(card);

        outer.add(stack);
        return outer;
    }

    private JPanel buildLobbyPanel() {
        CelebrationPanel panel = new CelebrationPanel(new BorderLayout(18, 18));
        panel.setBorder(BorderFactory.createEmptyBorder(24, 30, 24, 30));

        RoundedCardPanel header = new RoundedCardPanel(22, TriviaUiComponents.BG_CARD);
        header.setLayout(new BorderLayout(14, 6));
        header.setBorder(BorderFactory.createEmptyBorder(16, 22, 16, 22));

        JPanel titleLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        titleLeft.setOpaque(false);
        titleLeft.add(new CircleBadge("JQ", TriviaUiComponents.ACCENT_CRIMSON, 48));

        JPanel titleTexts = new JPanel();
        titleTexts.setLayout(new BoxLayout(titleTexts, BoxLayout.Y_AXIS));
        titleTexts.setOpaque(false);

        JLabel brandTag = new JLabel("JUSTICIA QUIZ");
        brandTag.setFont(TriviaUiComponents.createFont(Font.BOLD, 13));
        brandTag.setForeground(TriviaUiComponents.ACCENT_YELLOW);

        lobbyWelcomeLabel = new JLabel("¡Bienvenido!");
        lobbyWelcomeLabel.setFont(TriviaUiComponents.FONT_TITLE);
        lobbyWelcomeLabel.setForeground(TriviaUiComponents.TEXT_PRIMARY);

        JLabel rules = new JLabel("Comandos: Adivinar (guess), Otra pista (more, máx. 4) y Siguiente (next).");
        rules.setFont(TriviaUiComponents.FONT_BODY);
        rules.setForeground(TriviaUiComponents.TEXT_MUTED);

        titleTexts.add(brandTag);
        titleTexts.add(lobbyWelcomeLabel);
        titleTexts.add(rules);
        titleLeft.add(titleTexts);

        header.add(titleLeft, BorderLayout.CENTER);
        panel.add(header, BorderLayout.NORTH);

        RoundedCardPanel boardCard = new RoundedCardPanel(22, TriviaUiComponents.BG_CARD);
        boardCard.setLayout(new BorderLayout(10, 12));
        boardCard.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        JLabel boardTitle = new JLabel("MARCADOR HISTÓRICO");
        boardTitle.setFont(TriviaUiComponents.FONT_SUBTITLE);
        boardTitle.setForeground(TriviaUiComponents.ACCENT_YELLOW);
        boardCard.add(boardTitle, BorderLayout.NORTH);

        lobbyTableModel = createLeaderboardModel();
        JTable table = createStyledTable(lobbyTableModel);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(TriviaUiComponents.BORDER_SUBTLE));
        scroll.getViewport().setBackground(TriviaUiComponents.BG_CARD_DARK);
        boardCard.add(scroll, BorderLayout.CENTER);
        panel.add(boardCard, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 4));
        actions.setOpaque(false);

        startGameBtn = new AnimatedButton(
                "INICIAR PARTIDA (60s)",
                TriviaUiComponents.ACCENT_GREEN,
                new Color(74, 238, 120)
        );
        startGameBtn.setForeground(TriviaUiComponents.TEXT_DARK);
        startGameBtn.setPreferredSize(new Dimension(250, 48));
        startGameBtn.addActionListener(e -> {
            audioPlayer.stopAll();
            sendJson(JsonFraming.buildMessage("start_game", new JSONObject()));
        });

        AnimatedButton exitBtn = new AnimatedButton(
                "Salir",
                TriviaUiComponents.ACCENT_CRIMSON,
                TriviaUiComponents.ACCENT_CRIMSON_HOVER
        );
        exitBtn.setPreferredSize(new Dimension(140, 48));
        exitBtn.addActionListener(e -> disconnectAndExit());

        actions.add(startGameBtn);
        actions.add(exitBtn);
        panel.add(actions, BorderLayout.SOUTH);

        return panel;
    }

    private JPanel buildGamePanel() {
        CelebrationPanel panel = new CelebrationPanel(new BorderLayout(16, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 22, 16, 22));

        JPanel topHeader = new JPanel(new BorderLayout(14, 8));
        topHeader.setOpaque(false);

        JPanel questionRow = new JPanel(new BorderLayout(14, 0));
        questionRow.setOpaque(false);

        roundCircleBadge = new CircleBadge("1", TriviaUiComponents.ACCENT_CRIMSON, 52);

        JLabel mainQuestionTitle = new JLabel("¿QUIÉN DIJO ESTA FRASE?", SwingConstants.CENTER);
        mainQuestionTitle.setFont(TriviaUiComponents.createFont(Font.BOLD, 30));
        mainQuestionTitle.setForeground(Color.WHITE);

        muteBtn = new AnimatedButton("Audio: ON", TriviaUiComponents.BG_CARD_DARK, TriviaUiComponents.BG_CARD);
        muteBtn.setPreferredSize(new Dimension(122, 38));
        muteBtn.addActionListener(e -> toggleMute());

        questionRow.add(roundCircleBadge, BorderLayout.WEST);
        questionRow.add(mainQuestionTitle, BorderLayout.CENTER);
        questionRow.add(muteBtn, BorderLayout.EAST);

        JPanel statsStrip = new JPanel(new BorderLayout());
        statsStrip.setOpaque(false);

        JPanel badgesRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        badgesRow.setOpaque(false);
        gamePlayerBadge = createBadge("Jugador: -", TriviaUiComponents.ACCENT_CYAN);
        gameSolvedBadge = createBadge("Aciertos: 0 / 3", TriviaUiComponents.ACCENT_GREEN);
        gameScoreBadge = createBadge("Puntaje: 0 pts", TriviaUiComponents.ACCENT_YELLOW);
        badgesRow.add(gamePlayerBadge);
        badgesRow.add(gameSolvedBadge);
        badgesRow.add(gameScoreBadge);

        JLabel brandWatermark = new JLabel("JUSTICIA QUIZ  •  TCP");
        brandWatermark.setFont(TriviaUiComponents.createFont(Font.BOLD, 13));
        brandWatermark.setForeground(new Color(220, 236, 255));

        statsStrip.add(badgesRow, BorderLayout.WEST);
        statsStrip.add(brandWatermark, BorderLayout.EAST);

        topHeader.add(questionRow, BorderLayout.NORTH);
        topHeader.add(statsStrip, BorderLayout.SOUTH);
        panel.add(topHeader, BorderLayout.NORTH);

        JPanel centerSplit = new JPanel(new GridLayout(1, 2, 20, 0));
        centerSplit.setOpaque(false);

        imageCard = new RoundedCardPanel(22, new Color(0, 48, 194, 105));
        imageCard.setBaseBorderColor(new Color(255, 255, 255, 75));
        imageCard.setLayout(new BorderLayout(6, 6));
        imageCard.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        characterImagePanel = new FadeImagePanel();
        characterImagePanel.setPolaroidFrame(true);
        imageCard.add(characterImagePanel, BorderLayout.CENTER);

        clueCard = new RoundedCardPanel(22, new Color(0, 48, 194, 120));
        clueCard.setBaseBorderColor(new Color(255, 255, 255, 85));
        clueCard.setLayout(new BorderLayout(10, 10));
        clueCard.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel clueHeader = new JPanel(new BorderLayout());
        clueHeader.setOpaque(false);
        JLabel pistasLabel = new JLabel("FRASES PISTA");
        pistasLabel.setFont(TriviaUiComponents.FONT_SUBTITLE);
        pistasLabel.setForeground(Color.WHITE);

        clueCountLabel = new JLabel("Pista 1 / 4");
        clueCountLabel.setFont(TriviaUiComponents.FONT_BOLD);
        clueCountLabel.setForeground(TriviaUiComponents.ACCENT_YELLOW);
        clueHeader.add(pistasLabel, BorderLayout.WEST);
        clueHeader.add(clueCountLabel, BorderLayout.EAST);

        cluesListContainer = new JPanel();
        cluesListContainer.setLayout(new BoxLayout(cluesListContainer, BoxLayout.Y_AXIS));
        cluesListContainer.setOpaque(false);
        cluesListContainer.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 2));

        JScrollPane clueScroll = new JScrollPane(cluesListContainer);
        clueScroll.setOpaque(false);
        clueScroll.getViewport().setOpaque(false);
        clueScroll.setBorder(BorderFactory.createEmptyBorder());
        clueScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

        JPanel bottomControls = new JPanel();
        bottomControls.setLayout(new BoxLayout(bottomControls, BoxLayout.Y_AXIS));
        bottomControls.setOpaque(false);

        timerBar = new SmoothTimerBar();
        timerBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        timerBar.setAlignmentX(Component.LEFT_ALIGNMENT);

        feedbackLabel = new FadeLabel("Escribe el nombre del personaje y pulsa Adivinar.");
        feedbackLabel.setFont(TriviaUiComponents.FONT_BOLD);
        feedbackLabel.setForeground(TriviaUiComponents.ACCENT_YELLOW);
        feedbackLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        RoundedCardPanel answerPill = new RoundedCardPanel(26, TriviaUiComponents.BG_WHITE);
        answerPill.setBaseBorderColor(Color.WHITE);
        answerPill.setLayout(new BorderLayout(10, 0));
        answerPill.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 12));
        answerPill.setMaximumSize(new Dimension(Integer.MAX_VALUE, 54));
        answerPill.setAlignmentX(Component.LEFT_ALIGNMENT);

        CircleBadge answerBadge = new CircleBadge("?", TriviaUiComponents.ACCENT_CRIMSON, 36);
        answerField = TriviaUiComponents.createStyledTextField(20);
        answerField.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        answerField.addActionListener(e -> submitGuess());

        answerPill.add(answerBadge, BorderLayout.WEST);
        answerPill.add(answerField, BorderLayout.CENTER);

        JPanel buttonsRow = new JPanel(new GridLayout(1, 3, 10, 0));
        buttonsRow.setOpaque(false);
        buttonsRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        buttonsRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        guessBtn = new AnimatedButton("Adivinar", TriviaUiComponents.ACCENT_GREEN, new Color(74, 238, 120));
        guessBtn.setForeground(TriviaUiComponents.TEXT_DARK);
        moreBtn = new AnimatedButton("Otra pista", TriviaUiComponents.ACCENT_CRIMSON, TriviaUiComponents.ACCENT_CRIMSON_HOVER);
        nextBtn = new AnimatedButton("Siguiente", TriviaUiComponents.ACCENT_AMBER, new Color(251, 146, 60));

        guessBtn.addActionListener(e -> submitGuess());
        moreBtn.addActionListener(e -> sendJson(JsonFraming.buildMessage("more", new JSONObject())));
        nextBtn.addActionListener(e -> {
            audioPlayer.stop();
            sendJson(JsonFraming.buildMessage("next", new JSONObject()));
        });

        buttonsRow.add(guessBtn);
        buttonsRow.add(moreBtn);
        buttonsRow.add(nextBtn);

        bottomControls.add(timerBar);
        bottomControls.add(Box.createVerticalStrut(10));
        bottomControls.add(feedbackLabel);
        bottomControls.add(Box.createVerticalStrut(8));
        bottomControls.add(answerPill);
        bottomControls.add(Box.createVerticalStrut(10));
        bottomControls.add(buttonsRow);

        clueCard.add(clueHeader, BorderLayout.NORTH);
        clueCard.add(clueScroll, BorderLayout.CENTER);
        clueCard.add(bottomControls, BorderLayout.SOUTH);

        centerSplit.add(imageCard);
        centerSplit.add(clueCard);
        panel.add(centerSplit, BorderLayout.CENTER);

        return panel;
    }

    private JPanel buildRevealPanel() {
        revealCelebrationPanel = new CelebrationPanel(new BorderLayout(16, 12));
        revealCelebrationPanel.setBorder(BorderFactory.createEmptyBorder(18, 28, 18, 28));

        revealHeaderCard = new RoundedCardPanel(22, TriviaUiComponents.BG_CARD);
        revealHeaderCard.setLayout(new BorderLayout(12, 6));
        revealHeaderCard.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));
        revealHeaderCard.setBaseBorderColor(TriviaUiComponents.ACCENT_GREEN);

        JPanel leftTitle = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        leftTitle.setOpaque(false);
        leftTitle.add(new CircleBadge("✓", TriviaUiComponents.ACCENT_GREEN, 44));

        revealTitleLabel = new FadeLabel("¡PERSONAJE ADIVINADO!");
        revealTitleLabel.setFont(TriviaUiComponents.createFont(Font.BOLD, 24));
        revealTitleLabel.setForeground(Color.WHITE);
        leftTitle.add(revealTitleLabel);

        JPanel rightBadges = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 6));
        rightBadges.setOpaque(false);
        revealPointsBadge = new AnimatedBadgeLabel("+100 pts", TriviaUiComponents.ACCENT_YELLOW);
        revealProgressBadge = new AnimatedBadgeLabel("Aciertos: 1 / 3", TriviaUiComponents.ACCENT_GREEN);
        rightBadges.add(revealPointsBadge);
        rightBadges.add(revealProgressBadge);

        revealHeaderCard.add(leftTitle, BorderLayout.WEST);
        revealHeaderCard.add(rightBadges, BorderLayout.EAST);
        revealCelebrationPanel.add(revealHeaderCard, BorderLayout.NORTH);

        revealShowcaseCard = new RoundedCardPanel(24, new Color(0, 48, 194, 110));
        revealShowcaseCard.setLayout(new BorderLayout(12, 10));
        revealShowcaseCard.setBorder(BorderFactory.createEmptyBorder(14, 24, 14, 24));
        revealShowcaseCard.setBaseBorderColor(new Color(255, 255, 255, 95));

        revealImagePanel = new FadeImagePanel();
        revealImagePanel.setPolaroidFrame(true);
        revealImagePanel.setDramaticReveal(true);
        revealImagePanel.setPreferredSize(new Dimension(560, 355));
        revealShowcaseCard.add(revealImagePanel, BorderLayout.CENTER);

        JPanel infoBox = new JPanel();
        infoBox.setLayout(new BoxLayout(infoBox, BoxLayout.Y_AXIS));
        infoBox.setOpaque(false);
        infoBox.setBorder(BorderFactory.createEmptyBorder(4, 16, 4, 16));

        revealNameLabel = new FadeLabel("Nombre del personaje");
        revealNameLabel.setFont(TriviaUiComponents.createFont(Font.BOLD, 30));
        revealNameLabel.setForeground(TriviaUiComponents.ACCENT_YELLOW);
        revealNameLabel.setHorizontalAlignment(SwingConstants.CENTER);
        revealNameLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        RoundedCardPanel descPill = new RoundedCardPanel(22, TriviaUiComponents.BG_WHITE);
        descPill.setBaseBorderColor(Color.WHITE);
        descPill.setLayout(new BorderLayout());
        descPill.setBorder(BorderFactory.createEmptyBorder(10, 22, 10, 22));
        descPill.setMaximumSize(new Dimension(720, 68));
        descPill.setAlignmentX(Component.CENTER_ALIGNMENT);

        revealDescLabel = new FadeLabel("");
        revealDescLabel.setFont(TriviaUiComponents.createFont(Font.BOLD, 15));
        revealDescLabel.setForeground(TriviaUiComponents.TEXT_DARK);
        revealDescLabel.setHorizontalAlignment(SwingConstants.CENTER);
        descPill.add(revealDescLabel, BorderLayout.CENTER);

        JPanel audioRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 4));
        audioRow.setOpaque(false);
        revealAudioWave = new AudioWaveIndicator();
        revealReplayBtn = new AnimatedButton("Repetir audio", TriviaUiComponents.ACCENT_CRIMSON, TriviaUiComponents.ACCENT_CRIMSON_HOVER);
        revealReplayBtn.setPreferredSize(new Dimension(150, 38));
        revealReplayBtn.addActionListener(e -> replayRevealCharacterAudio());
        audioRow.add(revealAudioWave);
        audioRow.add(revealReplayBtn);

        infoBox.add(revealNameLabel);
        infoBox.add(Box.createVerticalStrut(8));
        infoBox.add(descPill);
        infoBox.add(Box.createVerticalStrut(8));
        infoBox.add(audioRow);

        revealShowcaseCard.add(infoBox, BorderLayout.SOUTH);
        revealCelebrationPanel.add(revealShowcaseCard, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 4));
        footer.setOpaque(false);

        revealContinueBtn = new AnimatedButton(
                "Siguiente personaje  →",
                TriviaUiComponents.ACCENT_GREEN,
                new Color(74, 238, 120)
        );
        revealContinueBtn.setForeground(TriviaUiComponents.TEXT_DARK);
        revealContinueBtn.setFont(TriviaUiComponents.createFont(Font.BOLD, 16));
        revealContinueBtn.setPreferredSize(new Dimension(290, 48));
        revealContinueBtn.addActionListener(e -> continueFromReveal());

        footer.add(revealContinueBtn);
        revealCelebrationPanel.add(footer, BorderLayout.SOUTH);

        return revealCelebrationPanel;
    }

    private JPanel buildEndPanel() {
        endCelebrationPanel = new CelebrationPanel(new BorderLayout(16, 16));
        endCelebrationPanel.setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        JPanel panel = endCelebrationPanel;

        endBannerCard = new RoundedCardPanel(20, TriviaUiComponents.BG_CARD);
        endBannerCard.setLayout(new BoxLayout(endBannerCard, BoxLayout.Y_AXIS));
        endBannerCard.setBorder(BorderFactory.createEmptyBorder(16, 22, 16, 22));

        endTitleLabel = new JLabel("FIN DE LA PARTIDA", SwingConstants.CENTER);
        endTitleLabel.setFont(TriviaUiComponents.createFont(Font.BOLD, 28));
        endTitleLabel.setForeground(TriviaUiComponents.ACCENT_GREEN);
        endTitleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        endSummaryLabel = new JLabel("", SwingConstants.CENTER);
        endSummaryLabel.setFont(TriviaUiComponents.FONT_BODY);
        endSummaryLabel.setForeground(TriviaUiComponents.TEXT_PRIMARY);
        endSummaryLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        endStatsLabel = new JLabel("", SwingConstants.CENTER);
        endStatsLabel.setFont(TriviaUiComponents.FONT_SUBTITLE);
        endStatsLabel.setForeground(TriviaUiComponents.ACCENT_YELLOW);
        endStatsLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        endBannerCard.add(endTitleLabel);
        endBannerCard.add(Box.createVerticalStrut(6));
        endBannerCard.add(endSummaryLabel);
        endBannerCard.add(Box.createVerticalStrut(6));
        endBannerCard.add(endStatsLabel);
        panel.add(endBannerCard, BorderLayout.NORTH);

        JPanel midSplit = new JPanel(new GridLayout(1, 2, 18, 0));
        midSplit.setOpaque(false);

        RoundedCardPanel endImgCard = new RoundedCardPanel(20, TriviaUiComponents.BG_CARD);
        endImgCard.setLayout(new BorderLayout());
        endImgCard.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        endImagePanel = new FadeImagePanel();
        endImgCard.add(endImagePanel, BorderLayout.CENTER);

        RoundedCardPanel endBoardCard = new RoundedCardPanel(20, TriviaUiComponents.BG_CARD);
        endBoardCard.setLayout(new BorderLayout(8, 10));
        endBoardCard.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JLabel lbTitle = new JLabel("Marcador Actualizado");
        lbTitle.setFont(TriviaUiComponents.FONT_SUBTITLE);
        lbTitle.setForeground(TriviaUiComponents.ACCENT_CYAN);
        endBoardCard.add(lbTitle, BorderLayout.NORTH);

        endTableModel = createLeaderboardModel();
        JTable endTable = createStyledTable(endTableModel);
        JScrollPane scroll = new JScrollPane(endTable);
        scroll.setBorder(BorderFactory.createLineBorder(TriviaUiComponents.BORDER_SUBTLE));
        scroll.getViewport().setBackground(TriviaUiComponents.BG_CARD_DARK);
        endBoardCard.add(scroll, BorderLayout.CENTER);

        midSplit.add(endImgCard);
        midSplit.add(endBoardCard);
        panel.add(midSplit, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.CENTER, 18, 6));
        footer.setOpaque(false);

        JLabel askAgain = new JLabel("¿Deseas jugar otra partida?");
        askAgain.setFont(TriviaUiComponents.FONT_SUBTITLE);
        askAgain.setForeground(TriviaUiComponents.TEXT_PRIMARY);

        playAgainYesBtn = new AnimatedButton("Sí, jugar de nuevo", TriviaUiComponents.ACCENT_GREEN, new Color(74, 238, 120));
        playAgainYesBtn.setForeground(TriviaUiComponents.TEXT_DARK);
        playAgainYesBtn.setPreferredSize(new Dimension(210, 46));
        playAgainYesBtn.addActionListener(e -> sendPlayAgain("yes"));

        playAgainNoBtn = new AnimatedButton("No, salir", TriviaUiComponents.ACCENT_CRIMSON, TriviaUiComponents.ACCENT_CRIMSON_HOVER);
        playAgainNoBtn.setPreferredSize(new Dimension(160, 46));
        playAgainNoBtn.addActionListener(e -> sendPlayAgain("no"));

        footer.add(askAgain);
        footer.add(playAgainYesBtn);
        footer.add(playAgainNoBtn);
        panel.add(footer, BorderLayout.SOUTH);

        return panel;
    }

    private void connectToServer() {
        String host = hostField.getText().trim();
        String portStr = portField.getText().trim();
        String name = nameField.getText().trim();

        if (host.isEmpty()) {
            setLoginStatus("Ingresa el host o IP del servidor.", TriviaUiComponents.ACCENT_RED);
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portStr);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            setLoginStatus("Puerto inválido. Usa un número entre 1 y 65535.", TriviaUiComponents.ACCENT_RED);
            return;
        }
        if (name.isEmpty()) {
            setLoginStatus("Ingresa tu nombre antes de conectar.", TriviaUiComponents.ACCENT_CRIMSON);
            nameField.requestFocusInWindow();
            return;
        }

        connectBtn.setEnabled(false);
        setLoginStatus("Conectando a " + host + ":" + port + "...", TriviaUiComponents.BG_MAIN);

        Thread connector = new Thread(() -> {
            try {
                Socket s = new Socket(host, port);
                s.setTcpNoDelay(true);
                DataInputStream dis = new DataInputStream(s.getInputStream());
                DataOutputStream dos = new DataOutputStream(s.getOutputStream());

                this.socket = s;
                this.in = dis;
                this.out = dos;
                this.connected.set(true);
                this.intentionalDisconnect = false;

                JSONObject helloPayload = new JSONObject();
                helloPayload.put("name", name);
                JsonFraming.send(dos, JsonFraming.buildMessage("hello", helloPayload));

                startReaderLoop();
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> {
                    connectBtn.setEnabled(true);
                    setLoginStatus("No se pudo conectar: " + ex.getMessage(), TriviaUiComponents.ACCENT_RED);
                });
            }
        }, "trivia-connector");
        connector.setDaemon(true);
        connector.start();
    }

    private void startReaderLoop() {
        Thread reader = new Thread(() -> {
            try {
                while (connected.get()) {
                    JSONObject msg = JsonFraming.receive(in);
                    if (msg == null) {
                        break;
                    }
                    SwingUtilities.invokeLater(() -> handleServerMessage(msg));
                }
            } catch (Exception ex) {
                if (!intentionalDisconnect) {
                    SwingUtilities.invokeLater(() -> {
                        timerBar.stopCountdown();
                        audioPlayer.stopAll();
                        JOptionPane.showMessageDialog(
                                this,
                                "Se perdió la conexión con el servidor:\n" + ex.getMessage(),
                                "Conexión cerrada",
                                JOptionPane.WARNING_MESSAGE
                        );
                        resetToLogin();
                    });
                }
            } finally {
                closeSocketQuietly();
            }
        }, "trivia-reader");
        reader.setDaemon(true);
        reader.start();
    }

    private void handleServerMessage(JSONObject msg) {
        String type = msg.optString("type", "");
        JSONObject payload = msg.optJSONObject("payload");
        if (payload == null) {
            payload = new JSONObject();
        }

        switch (type) {
            case "welcome":
                handleWelcome(payload);
                break;
            case "question":
                handleQuestion(payload);
                break;
            case "clue":
                handleClue(payload);
                break;
            case "guess_result":
                handleGuessResult(payload);
                break;
            case "game_over":
                handleGameOver(payload);
                break;
            case "goodbye":
                handleGoodbye(payload);
                break;
            case "error":
                handleError(payload);
                break;
            default:
                System.err.println("[Cliente] Mensaje desconocido: " + type);
        }
    }

    private void handleWelcome(JSONObject payload) {
        this.playerName = payload.optString("player", "Jugador");
        lobbyWelcomeLabel.setText(payload.optString("message", "¡Bienvenido, " + playerName + "!"));
        populateLeaderboard(lobbyTableModel, payload.optJSONArray("leaderboard"));
        gamePlayerBadge.setText("Jugador: " + playerName);
        cardLayout.show(rootCards, CARD_LOBBY);
    }

    private void handleQuestion(JSONObject payload) {
        revealCelebrationPanel.stopCelebration();
        endCelebrationPanel.stopCelebration();
        revealImagePanel.setCelebrationGlow(null);
        showingRevealScreen = false;
        revealLeadsToGameOver = false;
        pendingGameOver = null;
        getRootPane().setDefaultButton(null);

        int round = payload.optInt("round", 1);
        int solved = payload.optInt("solved", 0);
        int target = payload.optInt("target", 3);
        int score = payload.optInt("score", 0);
        int remaining = payload.optInt("remainingSeconds", 60);
        int clueIndex = payload.optInt("clueIndex", 1);
        int maxClues = payload.optInt("maxClues", 4);
        String clueText = payload.optString("clue", "");
        String imageBase64 = payload.optString("imageBase64", "");

        gameSolvedBadge.setText("Aciertos: " + solved + " / " + target);
        gameScoreBadge.setText("Puntaje: " + score + " pts");
        roundCircleBadge.setText(String.valueOf(round));
        clueCountLabel.setText("Pista " + clueIndex + " / " + maxClues);

        if (!gameTimerRunning) {
            timerBar.startCountdown(remaining);
            gameTimerRunning = true;
            timerPausedForReveal = false;
        } else if (timerPausedForReveal) {
            timerBar.resumeCountdown(remaining);
            timerPausedForReveal = false;
        } else {
            timerBar.syncRemainingSeconds(remaining);
        }

        BufferedImage img = decodeBase64Image(imageBase64);
        currentRoundImage = img;
        characterImagePanel.setCelebrationGlow(null);
        characterImagePanel.setImage(img);
        imageCard.flash(TriviaUiComponents.ACCENT_CYAN);

        cluesListContainer.removeAll();
        addClueCard(clueIndex, clueText);
        cluesListContainer.revalidate();
        cluesListContainer.repaint();

        moreBtn.setEnabled(clueIndex < maxClues);
        guessBtn.setEnabled(true);
        nextBtn.setEnabled(true);
        answerField.setEnabled(true);
        answerField.setText("");

        if (round == 1) {
            feedbackLabel.setTextAnimated("¡Partida iniciada! Adivina el personaje.", TriviaUiComponents.ACCENT_CYAN);
        } else {
            feedbackLabel.setTextAnimated("Nuevo personaje listo. ¡Adivina quién es!", TriviaUiComponents.ACCENT_CYAN);
        }

        cardLayout.show(rootCards, CARD_GAME);
        audioPlayer.startLoop(CharacterCatalog.TIMER_AUDIO);
        answerField.requestFocusInWindow();
    }

    private void handleClue(JSONObject payload) {
        int clueIndex = payload.optInt("clueIndex", 1);
        int maxClues = payload.optInt("maxClues", 4);
        String clueText = payload.optString("clue", "");
        int remaining = payload.optInt("remainingSeconds", 0);

        timerBar.syncRemainingSeconds(remaining);
        clueCountLabel.setText("Pista " + clueIndex + " / " + maxClues);
        addClueCard(clueIndex, clueText);
        cluesListContainer.revalidate();
        cluesListContainer.repaint();
        clueCard.flash(TriviaUiComponents.ACCENT_CYAN);

        moreBtn.setEnabled(clueIndex < maxClues);
        feedbackLabel.setTextAnimated("Nueva pista desbloqueada (" + clueIndex + "/" + maxClues + ").", TriviaUiComponents.ACCENT_CYAN);
        answerField.requestFocusInWindow();
    }

    private void handleGuessResult(JSONObject payload) {
        boolean correct = payload.optBoolean("correct", false);
        boolean hasWon = payload.optBoolean("hasWon", false);
        String message = payload.optString("message", "");
        int pointsEarned = payload.optInt("pointsEarned", 0);
        int score = payload.optInt("score", 0);
        int solved = payload.optInt("solved", 0);
        int target = payload.optInt("target", 3);
        int remaining = payload.optInt("remainingSeconds", 0);
        String audioFile = payload.optString("audioFile", "");
        String charAudio = payload.optString("characterAudioFile", "");
        String charName = payload.optString("characterName", "Personaje");
        String charDescription = payload.optString("characterDescription", "");
        String imageBase64 = payload.optString("imageBase64", "");

        timerBar.syncRemainingSeconds(remaining);

        if (correct) {
            audioPlayer.stopLoop();
            gameSolvedBadge.setTextWithPop("Aciertos: " + solved + " / " + target);
            gameScoreBadge.setTextWithPop("Puntaje: " + score + " pts");
            imageCard.flash(TriviaUiComponents.ACCENT_GREEN);
            clueCard.flash(TriviaUiComponents.ACCENT_GREEN);
            feedbackLabel.setTextAnimated(message, TriviaUiComponents.ACCENT_GREEN);

            if (hasWon) {
                gameTimerRunning = false;
                timerBar.stopCountdown();
            } else {
                timerBar.pauseCountdown();
                timerPausedForReveal = true;
            }

            BufferedImage revealImg = decodeBase64Image(imageBase64);
            if (revealImg == null) {
                revealImg = currentRoundImage;
            }

            showingRevealScreen = true;
            revealLeadsToGameOver = hasWon;
            lastRevealCharacterAudio = charAudio;

            revealTitleLabel.setTextAnimated(
                    hasWon ? "¡ÚLTIMO PERSONAJE ADIVINADO!" : "¡CORRECTO! ADIVINASTE AL PERSONAJE",
                    TriviaUiComponents.ACCENT_GREEN
            );
            revealPointsBadge.setTextWithPop("+" + pointsEarned + " pts");
            revealProgressBadge.setTextWithPop("Aciertos: " + solved + " / " + target);

            revealNameLabel.setTextAnimated(charName, TriviaUiComponents.ACCENT_YELLOW);
            revealDescLabel.setTextAnimated(
                    "<html><div style='width:650px; text-align:center'>" + escapeHtml(charDescription) + "</div></html>",
                    TriviaUiComponents.TEXT_DARK
            );

            revealImagePanel.setCelebrationGlow(TriviaUiComponents.ACCENT_GREEN);
            revealImagePanel.setImage(revealImg);
            revealHeaderCard.flash(TriviaUiComponents.ACCENT_GREEN);
            revealShowcaseCard.flash(TriviaUiComponents.ACCENT_CYAN);
            revealCelebrationPanel.startCelebration(
                    TriviaUiComponents.ACCENT_GREEN,
                    TriviaUiComponents.ACCENT_CYAN,
                    TriviaUiComponents.ACCENT_YELLOW,
                    TriviaUiComponents.ACCENT_AMBER
            );

            revealContinueBtn.setText(hasWon ? "¡Ver resultado final!  →" : "Siguiente personaje  →");
            revealContinueBtn.setEnabled(true);
            revealReplayBtn.setEnabled(!charAudio.isBlank());

            String revealTrack = !charAudio.isBlank() ? charAudio : audioFile;
            if (audioPlayer.isMuted()) {
                revealAudioWave.setPlaying(false, "Audio silenciado");
            } else {
                revealAudioWave.setPlaying(true, "Reproduciendo audio del personaje...");
                audioPlayer.playSequence(
                        () -> SwingUtilities.invokeLater(() -> revealAudioWave.setPlaying(false, "Audio finalizado")),
                        revealTrack
                );
            }

            cardLayout.show(rootCards, CARD_REVEAL);
            getRootPane().setDefaultButton(revealContinueBtn);
            revealContinueBtn.requestFocusInWindow();
        } else {
            imageCard.flash(TriviaUiComponents.ACCENT_RED);
            imageCard.shake();
            clueCard.flash(TriviaUiComponents.ACCENT_RED);
            clueCard.shake();
            feedbackLabel.setTextAnimated(message, TriviaUiComponents.ACCENT_RED);
            audioPlayer.play(audioFile);
            answerField.selectAll();
            answerField.requestFocusInWindow();
        }
    }

    private void replayRevealCharacterAudio() {
        if (lastRevealCharacterAudio == null || lastRevealCharacterAudio.isBlank()) {
            return;
        }
        if (audioPlayer.isMuted()) {
            revealAudioWave.setPlaying(false, "Audio silenciado");
            return;
        }
        revealAudioWave.setPlaying(true, "Reproduciendo audio del personaje...");
        audioPlayer.playSequence(
                () -> SwingUtilities.invokeLater(() -> revealAudioWave.setPlaying(false, "Audio finalizado")),
                lastRevealCharacterAudio
        );
    }

    private void continueFromReveal() {
        revealContinueBtn.setEnabled(false);
        revealCelebrationPanel.stopCelebration();
        revealImagePanel.setCelebrationGlow(null);
        revealAudioWave.setPlaying(false, "Audio detenido");
        audioPlayer.stop();
        showingRevealScreen = false;
        getRootPane().setDefaultButton(null);

        if (pendingGameOver != null) {
            JSONObject gameOverPayload = pendingGameOver;
            pendingGameOver = null;
            revealLeadsToGameOver = false;
            showGameOverScreen(gameOverPayload);
            return;
        }

        if (!revealLeadsToGameOver) {
            sendJson(JsonFraming.buildMessage("next", new JSONObject()));
        }
    }

    private void handleGameOver(JSONObject payload) {
        if (showingRevealScreen && revealLeadsToGameOver && payload.optBoolean("won", false)) {
            this.pendingGameOver = payload;
            return;
        }
        showGameOverScreen(payload);
    }

    private void showGameOverScreen(JSONObject payload) {
        gameTimerRunning = false;
        timerPausedForReveal = false;
        showingRevealScreen = false;
        revealLeadsToGameOver = false;
        pendingGameOver = null;
        timerBar.stopCountdown();
        audioPlayer.stopLoop();
        revealCelebrationPanel.stopCelebration();
        getRootPane().setDefaultButton(null);

        boolean won = payload.optBoolean("won", false);
        int score = payload.optInt("score", 0);
        int solved = payload.optInt("solved", 0);
        int target = payload.optInt("target", 3);
        String message = payload.optString("message", "");
        String audioFile = payload.optString("audioFile", "");
        String imageBase64 = payload.optString("imageBase64", "");

        audioPlayer.play(audioFile);

        Color theme = won ? TriviaUiComponents.ACCENT_GREEN : TriviaUiComponents.ACCENT_RED;
        endTitleLabel.setText(won ? "¡VICTORIA!" : "¡DERROTA!");
        endTitleLabel.setForeground(theme);
        endBannerCard.setBaseBorderColor(theme);
        endBannerCard.flash(theme);
        if (won) {
            endCelebrationPanel.startCelebration(
                    TriviaUiComponents.ACCENT_GREEN,
                    TriviaUiComponents.ACCENT_YELLOW,
                    TriviaUiComponents.ACCENT_CYAN,
                    TriviaUiComponents.ACCENT_AMBER,
                    TriviaUiComponents.ACCENT_PINK
            );
        } else {
            endCelebrationPanel.stopCelebration();
            endBannerCard.shake();
        }

        endSummaryLabel.setText(message);
        endStatsLabel.setText("Puntaje final: " + score + " pts   |   Personajes adivinados: " + solved + " / " + target);

        endImagePanel.setDramaticReveal(true);
        endImagePanel.setCelebrationGlow(theme);
        endImagePanel.setImage(decodeBase64Image(imageBase64));
        populateLeaderboard(endTableModel, payload.optJSONArray("leaderboard"));

        playAgainYesBtn.setEnabled(true);
        playAgainNoBtn.setEnabled(true);
        cardLayout.show(rootCards, CARD_END);
    }

    private void handleGoodbye(JSONObject payload) {
        intentionalDisconnect = true;
        audioPlayer.stopAll();
        timerBar.stopCountdown();
        String msg = payload.optString("message", "Sesión cerrada.");
        JOptionPane.showMessageDialog(this, msg, "Hasta pronto", JOptionPane.INFORMATION_MESSAGE);
        closeSocketQuietly();
        dispose();
        System.exit(0);
    }

    private void handleError(JSONObject payload) {
        String code = payload.optString("code", "ERROR");
        String message = payload.optString("message", "Ocurrió un error.");
        if ("NO_MORE_CLUES".equals(code)) {
            moreBtn.setEnabled(false);
        }
        clueCard.flash(TriviaUiComponents.ACCENT_YELLOW);
        feedbackLabel.setTextAnimated("[" + code + "] " + message, TriviaUiComponents.ACCENT_YELLOW);
        if (!connected.get()) {
            setLoginStatus(message, TriviaUiComponents.ACCENT_RED);
            connectBtn.setEnabled(true);
        }
    }

    private void submitGuess() {
        String answer = answerField.getText().trim();
        if (answer.isEmpty()) {
            clueCard.flash(TriviaUiComponents.ACCENT_YELLOW);
            feedbackLabel.setTextAnimated("Escribe un nombre antes de enviar tu intento.", TriviaUiComponents.ACCENT_YELLOW);
            answerField.requestFocusInWindow();
            return;
        }
        JSONObject payload = new JSONObject();
        payload.put("answer", answer);
        sendJson(JsonFraming.buildMessage("guess", payload));
    }

    private void sendPlayAgain(String choice) {
        audioPlayer.stopAll();
        endCelebrationPanel.stopCelebration();
        revealCelebrationPanel.stopCelebration();
        endImagePanel.setCelebrationGlow(null);
        playAgainYesBtn.setEnabled(false);
        playAgainNoBtn.setEnabled(false);
        if ("no".equals(choice)) {
            intentionalDisconnect = true;
        }
        JSONObject payload = new JSONObject();
        payload.put("choice", choice);
        sendJson(JsonFraming.buildMessage("play_again", payload));
    }

    private void toggleMute() {
        boolean nowMuted = !audioPlayer.isMuted();
        audioPlayer.setMuted(nowMuted);
        muteBtn.setText(nowMuted ? "Audio: OFF" : "Audio: ON");
    }

    private void sendJson(JSONObject msg) {
        if (!connected.get() || out == null) {
            return;
        }
        Thread sender = new Thread(() -> {
            try {
                JsonFraming.send(out, msg);
            } catch (IOException ex) {
                if (!intentionalDisconnect) {
                    SwingUtilities.invokeLater(() -> feedbackLabel.setTextAnimated(
                            "Error de envío: " + ex.getMessage(), TriviaUiComponents.ACCENT_RED));
                }
            }
        }, "trivia-sender");
        sender.setDaemon(true);
        sender.start();
    }

    private void disconnectAndExit() {
        intentionalDisconnect = true;
        audioPlayer.stopAll();
        timerBar.stopCountdown();
        if (connected.get() && out != null) {
            try {
                JsonFraming.send(out, JsonFraming.buildMessage("quit", new JSONObject()));
            } catch (IOException ignored) {
            }
        }
        closeSocketQuietly();
        dispose();
        System.exit(0);
    }

    private void shutdownAndExit() {
        disconnectAndExit();
    }

    private void resetToLogin() {
        gameTimerRunning = false;
        timerPausedForReveal = false;
        showingRevealScreen = false;
        revealLeadsToGameOver = false;
        pendingGameOver = null;
        audioPlayer.stopAll();
        revealCelebrationPanel.stopCelebration();
        endCelebrationPanel.stopCelebration();
        closeSocketQuietly();
        connectBtn.setEnabled(true);
        setLoginStatus("Desconectado. Puedes volver a conectar.", new Color(71, 85, 105));
        cardLayout.show(rootCards, CARD_LOGIN);
    }

    private void closeSocketQuietly() {
        connected.set(false);
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
            socket = null;
        }
    }

    private void addClueCard(int index, String clueText) {
        String html = "<html><body style='width: 300px'>" + escapeHtml(clueText) + "</body></html>";
        QuizPillCard item = new QuizPillCard(String.valueOf(index), TriviaUiComponents.ACCENT_CRIMSON, html);
        item.setAlignmentX(Component.LEFT_ALIGNMENT);
        item.setMaximumSize(new Dimension(Integer.MAX_VALUE, 84));
        item.flash(TriviaUiComponents.ACCENT_YELLOW);
        item.slideIn();

        if (cluesListContainer.getComponentCount() > 0) {
            cluesListContainer.add(Box.createVerticalStrut(10));
        }
        cluesListContainer.add(item);
    }

    private JPanel labeledField(String labelText, JTextField field, Color labelColor) {
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        JLabel lbl = new JLabel(labelText);
        lbl.setFont(TriviaUiComponents.FONT_BOLD);
        lbl.setForeground(labelColor);
        p.add(lbl, BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }

    private AnimatedBadgeLabel createBadge(String text, Color accent) {
        return new AnimatedBadgeLabel(text, accent);
    }

    private DefaultTableModel createLeaderboardModel() {
        return new DefaultTableModel(new String[]{"#", "Jugador", "Mejor Puntaje", "Victorias", "Partidas"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private JTable createStyledTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setBackground(TriviaUiComponents.BG_CARD_DARK);
        table.setForeground(TriviaUiComponents.TEXT_PRIMARY);
        table.setGridColor(TriviaUiComponents.BORDER_SUBTLE);
        table.setRowHeight(32);
        table.setFont(TriviaUiComponents.FONT_BODY);
        table.setSelectionBackground(TriviaUiComponents.ACCENT_INDIGO);
        table.setSelectionForeground(TriviaUiComponents.TEXT_PRIMARY);

        JTableHeader header = table.getTableHeader();
        header.setBackground(TriviaUiComponents.BG_CARD);
        header.setForeground(TriviaUiComponents.ACCENT_CYAN);
        header.setFont(TriviaUiComponents.FONT_BOLD);

        DefaultTableCellRenderer center = new DefaultTableCellRenderer();
        center.setHorizontalAlignment(SwingConstants.CENTER);
        center.setBackground(TriviaUiComponents.BG_CARD_DARK);
        center.setForeground(TriviaUiComponents.TEXT_PRIMARY);
        for (int i = 0; i < table.getColumnCount(); i++) {
            if (i != 1) {
                table.getColumnModel().getColumn(i).setCellRenderer(center);
            }
        }
        return table;
    }

    private void populateLeaderboard(DefaultTableModel model, JSONArray arr) {
        model.setRowCount(0);
        if (arr == null || arr.length() == 0) {
            model.addRow(new Object[]{"-", "Sin partidas registradas aún", "-", "-", "-"});
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.getJSONObject(i);
            model.addRow(new Object[]{
                    obj.optInt("rank", i + 1),
                    obj.optString("name", "-"),
                    obj.optInt("bestScore", 0) + " pts",
                    obj.optInt("wins", 0),
                    obj.optInt("gamesPlayed", 0)
            });
        }
    }

    private void setLoginStatus(String text, Color color) {
        loginStatusLabel.setText(text);
        loginStatusLabel.setForeground(color);
    }

    private static BufferedImage decodeBase64Image(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(base64);
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (Exception e) {
            System.err.println("[Imagen] Error decodificando Base64: " + e.getMessage());
            return null;
        }
    }

    private static String escapeHtml(String text) {
        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    public static void main(String[] args) {
        String host = args.length >= 1 ? args[0] : "localhost";
        int port = TriviaServer.DEFAULT_PORT;
        if (args.length >= 2) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException ignored) {
            }
        }

        final String finalHost = host;
        final int finalPort = port;
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            TriviaClient client = new TriviaClient(finalHost, finalPort);
            client.setVisible(true);
        });
    }
}
