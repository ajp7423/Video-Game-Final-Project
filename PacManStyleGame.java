import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.*;
import java.io.*;
import java.util.List;
import java.util.ArrayList;
import javax.imageio.*;

// JInput imports for Xbox controller
import net.java.games.input.Controller;
import net.java.games.input.ControllerEnvironment;
import net.java.games.input.Component;


// suppress JInput INFO logs
import java.util.Random;
import java.util.logging.Logger;
import java.util.logging.Level;

// Network imports
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.util.Iterator;
import java.util.stream.Collectors;

// AI types for each cop’s behavior
enum AIType { CHASER, AMBUSHER, SCATTER, RANDOM }

// Represents a player in the multiplayer game
class Player {
    int id; // Unique ID for the player
    int x, y;
    int dir;
    int score;
    int lives;
    boolean bribeMode;
    int bribeTimer;
    boolean gunMode;
    int ammoCounter;
    boolean bulletActive;
    int bulletX, bulletY;
    int bulletDir;
    // Add other player-specific properties

    public Player(int id, int startX, int startY) {
        this.id = id;
        this.x = startX;
        this.y = startY;
        this.dir = 0;
        this.score = 0;
        this.lives = 3;
        this.bribeMode = false;
        this.bribeTimer = 0;
        this.gunMode = false;
        this.ammoCounter = 0;
        this.bulletActive = false;
        this.bulletX = 0;
        this.bulletY = 0;
        this.bulletDir = -1;
    }

    // Method to draw the player (you'll need different sprites or colors)
    public void draw(Graphics g, BufferedImage sprite) {
        // Implement drawing logic for this player
        // Use the player's x, y, and dir
        int frame = 0;
        if (dir == 0) frame = 1;
        else if (dir == 2) frame = 3;
        else if (dir == 4) frame = 5;
        else if (dir == 6) frame = 7;
        g.drawImage(sprite, x, y, null);

        // Draw bullet if active
        if (bulletActive) {
            g.setColor(Color.YELLOW);
            g.fillOval(bulletX, bulletY, 10, 10);
        }
    }

    // Method to serialize player data for network transmission
    public byte[] toBytes() {
        ByteBuffer buffer = ByteBuffer.allocate(30); // Adjust size as needed
        buffer.putInt(id);
        buffer.putInt(x);
        buffer.putInt(y);
        buffer.putInt(dir);
        buffer.putInt(score);
        buffer.putInt(lives);
        buffer.putInt(bribeMode ? 1 : 0);
        buffer.putInt(bribeTimer);
        buffer.putInt(gunMode ? 1 : 0);
        buffer.putInt(ammoCounter);
        buffer.putInt(bulletActive ? 1 : 0);
        buffer.putInt(bulletX);
        buffer.putInt(bulletY);
        buffer.putInt(bulletDir);
        return buffer.array();
    }

    // Method to deserialize player data from network transmission
    public static Player fromBytes(byte[] data) {
        ByteBuffer buffer = ByteBuffer.wrap(data);
        int id = buffer.getInt();
        int x = buffer.getInt();
        int y = buffer.getInt();
        int dir = buffer.getInt();
        int score = buffer.getInt();
        int lives = buffer.getInt();
        boolean bribeMode = buffer.getInt() == 1;
        int bribeTimer = buffer.getInt();
        boolean gunMode = buffer.getInt() == 1;
        int ammoCounter = buffer.getInt();
        boolean bulletActive = buffer.getInt() == 1;
        int bulletX = buffer.getInt();
        int bulletY = buffer.getInt();
        int bulletDir = buffer.getInt();

        Player player = new Player(id, x, y);
        player.dir = dir;
        player.score = score;
        player.lives = lives;
        player.bribeMode = bribeMode;
        player.bribeTimer = bribeTimer;
        player.gunMode = gunMode;
        player.ammoCounter = ammoCounter;
        player.bulletActive = bulletActive;
        player.bulletX = bulletX;
        player.bulletY = bulletY;
        player.bulletDir = bulletDir;
        return player;
    }
}


// Officer Class (non-public so it can share this file)
class Officer {
    BufferedImage sprite;
    int x, y, dir;
    int tileSize = 20;
    public String name;

    private AIType ai;
    private int targetX, targetY;

    public Officer(String name, String spritePath, int x, int y, AIType ai) {
        this.name = name;
        this.x = x; this.y = y;
        this.dir = (int)(Math.random() * 4);  // 0=L,1=R,2=U,3=D
        this.ai  = ai;
        try {
            sprite = ImageIO.read(new File(spritePath));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void setTarget(int px, int py) {
        this.targetX = px;
        this.targetY = py;
    }

    public void move(int[][] maze) {
        // 0) Recompute direction toward the player every tick:
        this.dir = chooseDirection(maze);

        int speed = 2;
        int nextX = x, nextY = y;
        if (dir == 0)       nextX -= speed;
        else if (dir == 1)  nextX += speed;
        else if (dir == 2)  nextY -= speed;
        else if (dir == 3)  nextY += speed;

        int row = (nextY + tileSize/2) / tileSize;
        int col = (nextX + tileSize/2) / tileSize;
        if (maze[row][col] == 0) {
            x = nextX; y = nextY;
        } else {
            // if blocked, pick another chase direction immediately
            this.dir = chooseDirection(maze);
        }
    }

    public void draw(Graphics g, boolean bribe) {
        int[] frameMap = {1,0,2,3};
        int frame = frameMap[dir];
        int yOffset = (bribe && sprite.getHeight()>=64) ? sprite.getHeight()/2 : 0;
        BufferedImage sub;
        try {
            sub = sprite.getSubimage(frame*32, yOffset, 32,32);
        } catch (RasterFormatException ex) {
            sub = sprite.getSubimage(frame*32, 0,32,32);
        }
        g.drawImage(sub, x, y, null);
    }

    // AI helpers
    protected boolean canGo(int d, int[][] maze) {
        int tx = x + (d==1?tileSize:(d==0?-tileSize:0));
        int ty = y + (d==3?tileSize:(d==2?-tileSize:0));
        int row = (ty+tileSize/2)/tileSize, col = (tx+tileSize/2)/tileSize;
        return maze[row][col] == 0;
    }

    protected int chooseDirection(int[][] maze) {
        List<Integer> turns = new ArrayList<>();
        for (int d=0; d<4; d++) if (canGo(d, maze)) turns.add(d);
        if (turns.isEmpty()) return dir;

        switch (ai) {
            case CHASER:
                return greedy(turns, targetX, targetY);
            case AMBUSHER:
                int ax = targetX + ((dir==1?4:(dir==0?-4:0)) * tileSize);
                int ay = targetY + ((dir==3?4:(dir==2?-4:0)) * tileSize);
                return greedy(turns, ax, ay);
            case SCATTER:
                return greedy(turns, 0, 0);
            case RANDOM:
            default:
                return turns.get(new Random().nextInt(turns.size()));
        }
    }

    protected int greedy(List<Integer> turns, int tx, int ty) {
        double best=Double.MAX_VALUE; int pick=turns.get(0);
        for (int d:turns) {
            int cx = x + (d==1?tileSize:(d==0?-tileSize:0));
            int cy = y + (d==3?tileSize:(d==2?-tileSize:0));
            double dist = Math.pow(cx-tx,2) + Math.pow(cy-ty,2);
            if (dist<best) { best=dist; pick=d; }
        }
        return pick;
    }
}

class Boss extends Officer {
    private int health = 5; // Private access

    public Boss(int startX, int startY) {
        super("Tenpenny", "Cop Car (Black Boss Car).png", startX, startY, AIType.CHASER);
    }

    // Public getter for health
    public int getHealth() {
        return health;
    }

    @Override
    public void move(int[][] maze) {
        int speed = 3; // Faster than the default 2
        int nextX = x, nextY = y;
        if (dir == 0) nextX -= speed;
        else if (dir == 1) nextX += speed;
        else if (dir == 2) nextY -= speed;
        else if (dir == 3) nextY += speed;

        int row = (nextY + tileSize / 2) / tileSize;
        int col = (nextX + tileSize / 2) / tileSize;
        if (maze[row][col] == 0) {
            x = nextX;
            y = nextY;
        } else {
            dir = (int) (Math.random() * 4);
        }

        if (x % tileSize == 0 && y % tileSize == 0) {
            dir = chooseDirection(maze);
        }
    }

    public void takeDamage() {
        health--;
    }

    public boolean isDefeated() {
        return health <= 0;
    }

    public void draw(Graphics g, boolean bribeMode) {
        int[] frameMap = {1, 0, 2, 3};
        int frame = frameMap[dir];
        int yOffset = 0;
        BufferedImage sub;
        try {
            sub = sprite.getSubimage(frame * 32, yOffset, 40, 40);
        } catch (RasterFormatException ex) {
            sub = sprite.getSubimage(frame * 32, 0, 32, 32);
        }
        g.drawImage(sub, x, y, null);

        // Draw health bar
        int barWidth = 40;
        int barHeight = 6;
        int healthBarX = x;
        int healthBarY = y - 10;

        g.setColor(Color.RED);
        g.fillRect(healthBarX, healthBarY, barWidth, barHeight);

        g.setColor(Color.GREEN);
        int maxHealth = 5;  // Boss now takes 5 hits
        // Use the getter method to access health
        int currentHealthWidth = (int) ((getHealth() / (double) maxHealth) * barWidth);
        g.fillRect(healthBarX, healthBarY, currentHealthWidth, barHeight);

        g.setColor(Color.BLACK);
        g.drawRect(healthBarX, healthBarY, barWidth, barHeight);
    }
}

// Main Pac-Man Style game panel class
public class PacManStyleGame extends JPanel implements ActionListener, KeyListener {

    Timer timer;
    BufferedImage robberSprite;
    BufferedImage moneySprite;
    BufferedImage backgroundImage;
    BufferedImage moneyBagImage;
    BufferedImage flippedBackgroundImage;
    BufferedImage gunPowerUp;
    BufferedImage healthPowerUp;
    Boss boss;
    BufferedImage bossSprite;
    boolean bossLevel = false;
    boolean backgroundFlipped = false;

    // Multiplayer related fields
    private boolean isServer = false;
    private ServerSocketChannel serverSocketChannel;
    private Selector selector;
    private List<SocketChannel> clients = new ArrayList<>();
    private int nextPlayerId = 0;
    private List<Player> players = new ArrayList<>(); // List of all players
    private Player localPlayer; // The player controlled by this instance

    int tileSize = 20;

    // Maze and dot map arrays
    int[][] maze = new int[23][23];
    int[][] dotMap = new int[23][23];

    // These should ideally be per-player in a real MP game, but for simplicity:
    // The server will manage the authoritative state, and clients will display what the server sends.
    // Keeping these here for client-side display consistency, but server's values are used for logic.
    int score = 0;
    int lives = 3;
    boolean bribeMode = false;
    int bribeTimer = 0;
    boolean gunMode = false;
    int ammoCounter = 0;


    int level = 1;
    boolean horizontal = false;
    boolean inStartMenu = true;

    int[][] gunSpawnPositions = {
            {4, 19},
            {12, 7}};
    int[][] healthSpawnPositions = {
            {20, 17},
            {18, 2},};
    int[] gunRespawnTimer = new int[gunSpawnPositions.length];
    int[] healthRespawnTimer = new int[healthSpawnPositions.length];
    private boolean showLevelUp = false;
    private long levelUpStartTime = 0;
    private final int LEVEL_UP_DURATION = 1000;
    private boolean showBossFight = false;
    private long bossFightStartTime = 0;
    private final int BOSS_FIGHT_DURATION = 1000;

    Point aceSpawn = new Point(90, 120);
    Point stephaneSpawn = new Point(400, 120);
    Point jacksonSpawn = new Point(320, 285);
    Point donutSpawn = new Point(350, 400);


    // ─── new controller fields ───────────────────────────────────────────────
    private Controller xboxController;
    private Component xAxis, yAxis, pov, startButton, viewLbButton;
    private boolean lbWasDown = false;     // to detect edge-trigger

    boolean allMoneyCollected() {
        for (int row = 0; row < dotMap.length; row++) {
            for (int col = 0; col < dotMap[0].length; col++) {
                if (dotMap[row][col] == 1 || dotMap[row][col] == 2 || dotMap[row][col] == 3 || dotMap[row][col] == 4) return false;
            }
        }
        return true;
    }

    // Officers
    Officer Ace, Stephane, Jackson, DonutMan;

    // Constructor initializes game
    public PacManStyleGame() {
        setPreferredSize(new Dimension(460, 460));
        setBackground(Color.BLACK);
        setFocusable(true);
        addKeyListener(this);
        loadResources();
        loadMaze();
        initMoney();

        // ── SUPPRESS JINPUT LOGGING ─────────────────────────────
        Logger jinputLog = Logger.getLogger("net.java.games.input");
        jinputLog.setLevel(Level.OFF);
        jinputLog.setUseParentHandlers(false);

        setPreferredSize(new Dimension(460, 460));
        setBackground(Color.BLACK);
        setFocusable(true);
        addKeyListener(this);
        loadResources();
        loadMaze();
        initMoney();

        // ─── find the Xbox controller ───────────────────────────────────
        Controller[] controllers =
                ControllerEnvironment.getDefaultEnvironment().getControllers();
        for (Controller c : controllers) {
            if (c.getType() == Controller.Type.GAMEPAD) {
                xboxController = c;
                break;
            }
        }
        if (xboxController != null) {
            xAxis = xboxController.getComponent(Component.Identifier.Axis.X);
            yAxis = xboxController.getComponent(Component.Identifier.Axis.Y);
            pov = xboxController.getComponent(Component.Identifier.Axis.POV);
            startButton = xboxController.getComponent(Component.Identifier.Button._7);
            viewLbButton= xboxController.getComponent(Component.Identifier.Button._4);
        } else {
            System.out.println("No gamepad found; using keyboard only.");
        }

        // Initialize Officers
        Ace = new Officer("Ace", "Red Cop Car.png", 120, 90, AIType.CHASER);
        Stephane  = new Officer("Stephane",  "Pink Cop Car.png", 120, 400, AIType.AMBUSHER);
        Jackson   = new Officer("Jackson", "White Cop Car.png", 400, 100, AIType.CHASER);
        DonutMan  = new Officer("DonutMan",  "Donut Cop Car.png", 400, 350, AIType.AMBUSHER);

        timer = new Timer(40, this);
        // timer.start(); // Start timer only after starting or joining a game
        playSound(new File("start.wav"));
    }

    // Method to start the game as a server
    public void startServer(int port) {
        isServer = true;
        try {
            selector = Selector.open();
            serverSocketChannel = ServerSocketChannel.open();
            serverSocketChannel.bind(new InetSocketAddress(port));
            serverSocketChannel.configureBlocking(false);
            serverSocketChannel.register(selector, SelectionKey.OP_ACCEPT);
            System.out.println("Server started on port " + port);

            // Create the local player for the server
            localPlayer = new Player(nextPlayerId++, 15, 200);
            players.add(localPlayer);

            new Thread(this::runServer).start();
            timer.start(); // Start the game timer
        } catch (IOException e) {
            e.printStackTrace();
            System.err.println("Error starting server: " + e.getMessage());
        }
    }

    // Method to join a game as a client
    public void joinGame(String address, int port) {
        isServer = false;
        try {
            selector = Selector.open();
            SocketChannel clientChannel = SocketChannel.open(new InetSocketAddress(address, port));
            clientChannel.configureBlocking(false);
            clientChannel.register(selector, SelectionKey.OP_READ);
            clients.add(clientChannel); // The server will add this channel to its list of clients

            // Create the local player for the client (ID will be assigned by server)
            localPlayer = new Player(-1, 0, 0); // Placeholder position and ID

            new Thread(this::runClient).start();
            timer.start(); // Start the game timer
            System.out.println("Joined game at " + address + ":" + port);
        } catch (IOException e) {
            e.printStackTrace();
            System.err.println("Error joining game: " + e.getMessage());
            JOptionPane.showMessageDialog(this, "Could not connect to server.", "Connection Error", JOptionPane.ERROR_MESSAGE);
            inStartMenu = true; // Go back to start menu on connection failure
        }
    }

    // Server network loop
    private void runServer() {
        try {
            while (true) {
                selector.select();
                Iterator<SelectionKey> keys = selector.selectedKeys().iterator();

                while (keys.hasNext()) {
                    SelectionKey key = keys.next();
                    keys.remove();

                    if (key.isAcceptable()) {
                        SocketChannel clientChannel = serverSocketChannel.accept();
                        clientChannel.configureBlocking(false);
                        clientChannel.register(selector, SelectionKey.OP_READ);
                        clients.add(clientChannel);
                        System.out.println("Client connected: " + clientChannel.getRemoteAddress());

                        // Assign a new player ID and create a new player object
                        Player newPlayer = new Player(nextPlayerId++, 15, 200); // Assign a starting position
                        players.add(newPlayer);

                        // Send the new player their assigned ID
                        sendPlayerIdToClient(clientChannel, newPlayer.id);

                        // Send initial game state to the new client
                        sendGameStateToClient(clientChannel);

                    } else if (key.isReadable()) {
                        SocketChannel clientChannel = (SocketChannel) key.channel();
                        ByteBuffer buffer = ByteBuffer.allocate(1024);
                        int bytesRead = clientChannel.read(buffer);

                        if (bytesRead == -1) {
                            // Client disconnected
                            System.out.println("Client disconnected: " + clientChannel.getRemoteAddress());
                            clients.remove(clientChannel);
                            key.cancel();
                            clientChannel.close();
                            // Remove the corresponding player
                            removePlayerByChannel(clientChannel);
                        } else if (bytesRead > 0) {
                            buffer.flip();
                            // Process received data (e.g., player input)
                            processClientInput(clientChannel, buffer);
                        }
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // Client network loop
    private void runClient() {
        try {
            while (true) {
                selector.select();
                Iterator<SelectionKey> keys = selector.selectedKeys().iterator();

                while (keys.hasNext()) {
                    SelectionKey key = keys.next();
                    keys.remove();

                    if (key.isReadable()) {
                        SocketChannel serverChannel = (SocketChannel) key.channel();
                        ByteBuffer buffer = ByteBuffer.allocate(8192); // Adjust size as needed
                        int bytesRead = serverChannel.read(buffer);

                        if (bytesRead == -1) {
                            // Server disconnected
                            System.out.println("Server disconnected.");
                            key.cancel();
                            serverChannel.close();
                            // Handle game over or return to menu
                            JOptionPane.showMessageDialog(this, "Server disconnected.", "Connection Lost", JOptionPane.ERROR_MESSAGE);
                            System.exit(0); // Or return to start menu
                        } else if (bytesRead > 0) {
                            buffer.flip();
                            // Process received data
                            processServerMessage(buffer);
                        }
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // Method for the server to send the client their assigned player ID
    private void sendPlayerIdToClient(SocketChannel clientChannel, int playerId) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(8); // Message Type (int) + Player ID (int)
        buffer.putInt(2); // Message Type 2: Assign Player ID
        buffer.putInt(playerId);
        buffer.flip();
        while (buffer.hasRemaining()) {
            clientChannel.write(buffer);
        }
    }

    // Method for the server to send game state to a specific client
    private void sendGameStateToClient(SocketChannel clientChannel) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(8192); // Adjust size as needed

        buffer.putInt(1); // Message Type 1: Game State Update

        // Send maze and dot map (only needed once or on level change)
        // For simplicity, sending the whole map each time for now
        buffer.putInt(maze.length);
        buffer.putInt(maze[0].length);
        for (int[] row : maze) {
            for (int cell : row) {
                buffer.putInt(cell);
            }
        }
        buffer.putInt(dotMap.length);
        buffer.putInt(dotMap[0].length);
        for (int[] row : dotMap) {
            for (int cell : row) {
                buffer.putInt(cell);
            }
        }

        // Send player data
        buffer.putInt(players.size());
        for (Player player : players) {
            buffer.put(player.toBytes());
        }

        // Send officer data (simplified - you'd need to serialize officer state)
        buffer.putInt(Ace.x).putInt(Ace.y).putInt(Ace.dir);
        buffer.putInt(Stephane.x).putInt(Stephane.y).putInt(Stephane.dir);
        buffer.putInt(Jackson.x).putInt(Jackson.y).putInt(Jackson.dir);
        buffer.putInt(DonutMan.x).putInt(DonutMan.y).putInt(DonutMan.dir);

        // Send boss data if boss level
        buffer.putInt(bossLevel ? 1 : 0);
        if (bossLevel && boss != null) {
            buffer.putInt(boss.x).putInt(boss.y).putInt(boss.dir);
            buffer.putInt(boss.getHealth()); // Use the getter to send boss health
        }

        // Send other game state (level)
        buffer.putInt(level);

        buffer.flip();
        while (buffer.hasRemaining()) {
            clientChannel.write(buffer);
        }
    }

    // Method to broadcast game state to all clients
    private void broadcastGameState() {
        if (!isServer) return;

        ByteBuffer buffer = ByteBuffer.allocate(8192); // Adjust size as needed

        buffer.putInt(1); // Message Type 1: Game State Update

        // Send maze and dot map
        buffer.putInt(maze.length);
        buffer.putInt(maze[0].length);
        for (int[] row : maze) {
            for (int cell : row) {
                buffer.putInt(cell);
            }
        }
        buffer.putInt(dotMap.length);
        buffer.putInt(dotMap[0].length);
        for (int[] row : dotMap) {
            for (int cell : row) {
                buffer.putInt(cell);
            }
        }

        // Send player data
        buffer.putInt(players.size());
        for (Player player : players) {
            buffer.put(player.toBytes());
        }

        // Send officer data
        buffer.putInt(Ace.x).putInt(Ace.y).putInt(Ace.dir);
        buffer.putInt(Stephane.x).putInt(Stephane.y).putInt(Stephane.dir);
        buffer.putInt(Jackson.x).putInt(Jackson.y).putInt(Jackson.dir);
        buffer.putInt(DonutMan.x).putInt(DonutMan.y).putInt(DonutMan.dir);

        // Send boss data if boss level
        buffer.putInt(bossLevel ? 1 : 0);
        if (bossLevel && boss != null) {
            buffer.putInt(boss.x).putInt(boss.y).putInt(boss.dir);
            buffer.putInt(boss.getHealth()); // Use the getter to send boss health
        }

        // Send other game state
        buffer.putInt(level);

        buffer.flip();

        for (SocketChannel clientChannel : clients) {
            try {
                // Create a duplicate buffer for each client
                ByteBuffer duplicateBuffer = buffer.duplicate();
                while (duplicateBuffer.hasRemaining()) {
                    clientChannel.write(duplicateBuffer);
                }
            } catch (IOException e) {
                System.err.println("Error broadcasting to client: " + e.getMessage());
                // Handle client disconnection
            }
        }
    }

    // Method for the server to process client input
    private void processClientInput(SocketChannel clientChannel, ByteBuffer buffer) {
        // You'll need a protocol to define what data represents what
        // Message Type 0: Movement input
        // Message Type 1: Shoot input
        while (buffer.hasRemaining()) {
            int messageType = buffer.getInt();

            if (messageType == 0) { // Movement input
                int playerId = buffer.getInt();
                int newDir = buffer.getInt();
                // Find the player and update their direction
                for (Player player : players) {
                    if (player.id == playerId) {
                        player.dir = newDir;
                        break;
                    }
                }
            } else if (messageType == 1) { // Shoot input
                int playerId = buffer.getInt();
                // Find the player and trigger shooting logic for them on the server
                for (Player player : players) {
                    if (player.id == playerId) {
                        if (player.gunMode && player.ammoCounter > 0) {
                            shootBullet(player); // Server triggers the bullet logic
                            player.ammoCounter--;
                            if (player.ammoCounter == 0) player.gunMode = false;
                            playSound(new File("gunshot.wav")); // Play sound on server
                        }
                        break;
                    }
                }
            }
            // Add more message types for other actions (e.g., collecting money, using bribe)
        }
    }

    // Method for the client to process messages from the server
    private void processServerMessage(ByteBuffer buffer) {
        while (buffer.hasRemaining()) {
            int messageType = buffer.getInt();

            if (messageType == 1) { // Game State Update
                processGameStateUpdate(buffer);
            } else if (messageType == 2) { // Assign Player ID
                if (localPlayer.id == -1) { // Only assign if not already assigned
                    localPlayer.id = buffer.getInt();
                    System.out.println("Assigned Player ID: " + localPlayer.id);
                } else {
                    buffer.getInt(); // Consume the ID from the buffer
                }
            }
            // Add handling for other message types (e.g., game over, level up)
        }
    }

    // Method for the client to process game state updates from the server
    private void processGameStateUpdate(ByteBuffer buffer) {
        // Read maze and dot map
        int mazeRows = buffer.getInt();
        int mazeCols = buffer.getInt();
        maze = new int[mazeRows][mazeCols]; // Recreate maze array if dimensions change (e.g., level up)
        for (int r = 0; r < mazeRows; r++) {
            for (int c = 0; c < mazeCols; c++) {
                maze[r][c] = buffer.getInt();
            }
        }
        int dotMapRows = buffer.getInt();
        int dotMapCols = buffer.getInt();
        dotMap = new int[dotMapRows][dotMapCols]; // Recreate dotMap array
        for (int r = 0; r < dotMapRows; r++) {
            for (int c = 0; c < dotMapCols; c++) {
                dotMap[r][c] = buffer.getInt();
            }
        }

        // Read player data
        List<Player> updatedPlayers = new ArrayList<>();
        int numPlayers = buffer.getInt();
        for (int i = 0; i < numPlayers; i++) {
            byte[] playerData = new byte[30]; // Adjust size
            buffer.get(playerData);
            updatedPlayers.add(Player.fromBytes(playerData));
        }
        players = updatedPlayers; // Replace the local players list with the server's state

        // Find and update the local player object reference
        if (localPlayer != null && localPlayer.id != -1) {
            for (Player player : players) {
                if (player.id == localPlayer.id) {
                    localPlayer = player; // Update the reference
                    // Update client-side HUD variables from localPlayer
                    this.score = localPlayer.score;
                    this.lives = localPlayer.lives;
                    this.bribeMode = localPlayer.bribeMode;
                    this.bribeTimer = localPlayer.bribeTimer;
                    this.gunMode = localPlayer.gunMode;
                    this.ammoCounter = localPlayer.ammoCounter;
                    break;
                }
            }
        }


        // Read officer data
        Ace.x = buffer.getInt(); Ace.y = buffer.getInt(); Ace.dir = buffer.getInt();
        Stephane.x = buffer.getInt(); Stephane.y = buffer.getInt(); Stephane.dir = buffer.getInt();
        Jackson.x = buffer.getInt(); Jackson.y = buffer.getInt(); Jackson.dir = buffer.getInt();
        DonutMan.x = buffer.getInt(); DonutMan.y = buffer.getInt(); DonutMan.dir = buffer.getInt();

        // Read boss data if boss level
        bossLevel = buffer.getInt() == 1;
        if (bossLevel) {
            if (boss == null) {
                boss = new Boss(0, 0); // Create boss if it doesn't exist
            }
            boss.x = buffer.getInt();
            boss.y = buffer.getInt();
            boss.dir = buffer.getInt();
            // Use the setter (or a direct assignment if you add a setter) to update boss health
            // For simplicity, directly assigning the read health for now.
            // In a real game, the Boss object itself should manage its state based on server data.
            // boss.setHealth(buffer.getInt()); // If you add a setHealth method
            // Since we don't have a setHealth, we'll just update the internal health on the client's boss object
            // NOTE: This is slightly less ideal as the client's boss object isn't truly authoritative,
            // but it works for displaying the health bar. The server's Boss object holds the true health.
            int receivedBossHealth = buffer.getInt();
            // You'd need a way to update the private health field on the client's boss object.
            // A simple way for this example is to add a public method to Boss to set health for syncing.
            // For now, let's assume the draw method uses the received health directly or the Boss
            // class has a public getter as added above.
            // We don't need to store the received health in PacManStyleGame, as the Boss object has it.
        } else {
            boss = null; // Remove boss if not boss level
        }

        // Read other game state
        level = buffer.getInt();

        // Note: Player-specific states (score, lives, bribeMode, etc.) are now
        // part of the Player object received in the players list.

        repaint(); // Repaint the game based on the received state
    }


    // Method for the client to send input to the server
    private void sendInputToServer(int messageType, int value) {
        if (isServer || clients.isEmpty() || localPlayer == null || localPlayer.id == -1) return; // Only connected clients with assigned ID send input

        ByteBuffer buffer = ByteBuffer.allocate(12); // Adjust size: Message Type (int) + Player ID (int) + Value (int)
        buffer.putInt(messageType);
        buffer.putInt(localPlayer.id); // Send the player's ID
        buffer.putInt(value); // The input value (e.g., direction)
        buffer.flip();

        try {
            // Assuming only one server connection
            clients.get(0).write(buffer);
        } catch (IOException e) {
            System.err.println("Error sending input to server: " + e.getMessage());
            // Handle server disconnection
        }
    }


    // Load Cops vs. Robbers sprites
    void loadResources() {
        try {
            robberSprite = ImageIO.read(new File("joe.png"));
            moneySprite = ImageIO.read(new File("moneystack.png"));
            backgroundImage = ImageIO.read(new File("citybackground.png"));
            flippedBackgroundImage = ImageIO.read(new File("flippedcitybackground.png"));
            moneyBagImage = ImageIO.read(new File("moneybag.png"));
            bossSprite = ImageIO.read(new File("Cop Car (Black Boss Car).png"));
            gunPowerUp = ImageIO.read(new File("gunpowerup.png"));
            healthPowerUp = ImageIO.read(new File("pink ghost.png")); //STILL NEEDS WORK

        } catch (IOException e) {
            e.printStackTrace();
        }
    }


    List<String[]> loadLeaderboard(String filename) {
        List<String[]> list = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new FileReader(filename))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",");
                if (parts.length == 2) {
                    list.add(parts); // parts[0] = name, parts[1] = score
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return list;
    }

    void saveLeaderboard(List<String[]> list, String filename) {
        try (PrintWriter writer = new PrintWriter(new FileWriter(filename))) {
            for (String[] entry : list) {
                writer.println(entry[0] + "," + entry[1]);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void viewLeaderboard() {
        // Load leaderboard from file
        List<String[]> leaderboard = loadLeaderboard("leaderboard.txt");

        // Sort leaderboard based on score
        leaderboard.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));

        StringBuilder lbText = new StringBuilder("LEADERBOARD:\n");
        for (int i = 0; i < leaderboard.size(); i++) {
            lbText.append((i + 1) + ". " + leaderboard.get(i)[0] + " - $" + leaderboard.get(i)[1] + "\n");
        }

        // Show leaderboard
        JOptionPane.showMessageDialog(this, lbText.toString(), "Leaderboard", JOptionPane.INFORMATION_MESSAGE);
    }


    // Build simple maze layout
    void loadMaze() {
        for (int i = 0; i < 23; i++) {
            maze[0][i] = 1;
            maze[22][i] = 1;
            maze[i][0] = 1;
            maze[i][22] = 1;
        }

        // YOU HAVE TO MANUALLY PLACE THE WALLS ALONG THE CITY BUILDINGS. I HAVE THE WALLS PAINTED SO YOU CAN SEE WHAT YOU'RE DOING

        // Wall Formation and Collision For Building #1 Using Array List:
        maze[3][0] = 1;
        maze[3][1] = 1;
        maze[3][2] = 1;
        maze[3][3] = 1;
        maze[3][4] = 1;
        maze[3][5] = 1;
        maze[2][5] = 1;
        maze[1][5] = 1;
        maze[0][5] = 1;

        // Wall Formation and Collision For Building #2 Using Array List:
        maze[1][8] = 1;
        maze[2][8] = 1;
        maze[3][8] = 1;
        maze[3][9] = 1;
        maze[3][10] = 1;
        maze[3][11] = 1;
        maze[3][12] = 1;
        maze[3][13] = 1;
        maze[3][14] = 1;
        maze[3][15] = 1;
        maze[3][16] = 1;
        maze[3][17] = 1;
        maze[2][17] = 1;
        maze[1][17] = 1;

        // Wall Formation and Collision For Building #3 Using Array List:
        maze[1][19] = 1;
        maze[1][20] = 1;
        maze[1][21] = 1;
        maze[2][19] = 1;
        maze[3][19] = 1;
        maze[3][20] = 1;
        maze[3][21] = 1;

        // Wall Formation and Collision For Building #4 Using Array List:
        maze[6][8] = 1;
        maze[6][9] = 1;
        maze[6][10] = 1;
        maze[6][11] = 1;
        maze[7][8] = 1;
        maze[7][9] = 1;
        maze[7][10] = 1;
        maze[7][11] = 1;

        // Wall Formation and Collision For Building #5 Using Array List:
        maze[6][14] = 1;
        maze[6][15] = 1;
        maze[6][16] = 1;
        maze[6][17] = 1;
        maze[7][14] = 1;
        maze[7][15] = 1;
        maze[7][16] = 1;
        maze[7][17] = 1;

        // Wall Formation and Collision For Building #6 Using Array List:
        maze[6][20] = 1;
        maze[6][21] = 1;
        maze[7][20] = 1;
        maze[7][21] = 1;

        // Wall Formation and Collision For Building #7 Using Array List:
        maze[9][14] = 1;
        maze[9][15] = 1;
        maze[9][16] = 1;
        maze[9][17] = 1;
        maze[10][14] = 1;
        maze[10][15] = 1;
        maze[10][16] = 1;
        maze[10][17] = 1;
        maze[11][14] = 1;
        maze[11][15] = 1;
        maze[11][16] = 1;
        maze[11][17] = 1;

        // Wall Formation and Collision For Building #8 Using Array List:
        maze[9][20] = 1;
        maze[9][21] = 1;
        maze[10][20] = 1;
        maze[10][21] = 1;
        maze[11][20] = 1;
        maze[11][21] = 1;

        // Wall Formation and Collision For Building #9 Using Array List:
        maze[14][8] = 1;
        maze[14][9] = 1;
        maze[14][10] = 1;
        maze[14][11] = 1;
        maze[14][12] = 1;
        maze[14][13] = 1;
        maze[14][14] = 1;
        maze[14][15] = 1;
        maze[14][16] = 1;
        maze[14][17] = 1;
        maze[15][8] = 1;
        maze[15][17] = 1;
        maze[16][8] = 1;
        maze[16][17] = 1;
        maze[17][8] = 1;
        maze[17][9] = 1;
        maze[17][10] = 1;
        maze[17][11] = 1;
        maze[17][12] = 1;
        maze[17][13] = 1;
        maze[17][14] = 1;
        maze[17][15] = 1;
        maze[17][16] = 1;
        maze[17][17] = 1;

        // Wall Formation and Collision For Building #10 Using Array List:
        maze[15][20] = 1;
        maze[15][21] = 1;
        maze[16][20] = 1;
        maze[16][21] = 1;
        maze[17][21] = 1;
        maze[18][21] = 1;
        maze[19][21] = 1;
        maze[20][20] = 1;
        maze[20][21] = 1;
        maze[21][20] = 1;
        maze[21][21] = 1;

        // Wall Formation and Collision For Building #11 Using Array List:
        maze[19][8] = 1;
        maze[19][9] = 1;
        maze[19][10] = 1;
        maze[19][11] = 1;
        maze[19][12] = 1;
        maze[20][8] = 1;
        maze[20][12] = 1;
        maze[21][8] = 1;
        maze[21][12] = 1;

        // Wall Formation and Collision For Building #12 Using Array List:
        maze[19][15] = 1;
        maze[19][16] = 1;
        maze[19][17] = 1;
        maze[20][15] = 1;
        maze[20][17] = 1;
        maze[21][15] = 1;
        maze[21][17] = 1;

        // Wall Formation and Collision For Building #13 Using Array List:
        maze[9][8] = 1;
        maze[9][9] = 1;
        maze[9][10] = 1;
        maze[9][11] = 1;
        maze[9][12] = 1;
        maze[10][8] = 1;
        maze[10][12] = 1;
        maze[11][8] = 1;
        maze[11][9] = 1;
        maze[11][10] = 1;
        maze[11][11] = 1;
        maze[11][12] = 1;

    }

    // Place money stacks and money bags
    void initMoney() {
        for (int row = 0; row < 23; row++) {
            for (int col = 0; col < 23; col++) {
                dotMap[row][col] = 0; // Clear all first
            }
        }
        // placing money stacks that don't fit a pattern
        int[][] specificDots = {
                {10,13},{10,18},{15,18},{17,18},{19,18},{21,18},
                {18,9},{18,11},{18,14},{18,16},
                {19,13},{21,13},
                {12,9},{12,11},{12,13},{12,15},{12,17},{12,19},{12,21},
                {13,9},{13,11},{13,13},{13,15},{13,17},{13,19},{13,21},
                {8,9},{8,11},{8,13},{8,15},{8,17},{8,19},{8,21}
        };
        for (int[] pos : specificDots) {
            dotMap[pos[0]][pos[1]] = 1;
        }

        // filling rows 4 and 5 on only odd columns with money
        for (int row = 4; row <= 5; row++) {
            for (int col = 1; col <= 21; col += 2) {
                dotMap[row][col] = 1;
            }
        }

        // placing money at column 6 and 7 for each row specified
        int[] rows = {2, 7, 9, 11, 13, 15, 17, 19, 21};
        for (int row : rows) {
            dotMap[row][6] = 1;
            dotMap[row][7] = 1;
        }

        //placing money bags
        dotMap[20][1] = 2;
        dotMap[17][20] = 2;
        dotMap[6][12] = 2;
        dotMap[2][18] = 2;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        // 1) poll pad once
        if (xboxController != null) {
            xboxController.poll();

            boolean lbDown = (viewLbButton != null && viewLbButton.getPollData() == 1.0f);
            if (lbDown && !lbWasDown) {
                viewLeaderboard();
            }
            lbWasDown = lbDown;
        }

        // 2) start-menu “Start” button
        if (inStartMenu) {
            if ((startButton != null && startButton.getPollData() == 1.0f)) {
                showMultiplayerOptions(); // Show multiplayer options instead of starting directly
            }
            repaint();
            return;
        }

        // 3) game tick
        if (isServer) {
            updateGame(); // Server updates the game state
            broadcastGameState(); // Server sends state to clients
        } else {
            // Clients receive state updates in runClient thread
            // The client's game state is updated by processing server messages.
            // No game logic update on client side (in this basic model)
        }

        repaint();
    }

    // Method to show multiplayer options
    private void showMultiplayerOptions() {
        String[] options = {"Start Server", "Join Game"};
        int choice = JOptionPane.showOptionDialog(this, "Choose multiplayer option:", "Multiplayer",
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);

        if (choice == 0) { // Start Server
            String portStr = JOptionPane.showInputDialog(this, "Enter server port:", "8000");
            if (portStr != null && !portStr.trim().isEmpty()) {
                try {
                    int port = Integer.parseInt(portStr);
                    startServer(port);
                    inStartMenu = false;
                } catch (NumberFormatException ex) {
                    JOptionPane.showMessageDialog(this, "Invalid port number.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        } else if (choice == 1) { // Join Game
            String address = JOptionPane.showInputDialog(this, "Enter server address:", "localhost");
            String portStr = JOptionPane.showInputDialog(this, "Enter server port:", "8000");
            if (address != null && !address.trim().isEmpty() && portStr != null && !portStr.trim().isEmpty()) {
                try {
                    int port = Integer.parseInt(portStr);
                    joinGame(address, port);
                    inStartMenu = false;
                } catch (NumberFormatException ex) {
                    JOptionPane.showMessageDialog(this, "Invalid port number.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        }
    }

    int[][] mirrorArray(int[][] original, boolean horizontal) {
        int rows = original.length;
        int cols = original[0].length;
        int[][] mirrored = new int[rows][cols];

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                mirrored[row][col] = horizontal
                        ? original[row][cols - col - 1]
                        : original[rows - row - 1][col];
            }
        }
        return mirrored;
    }

    //flips the map for level 2
    void mirrorMazeAndDots() {
        maze = mirrorArray(maze, horizontal);
        dotMap = mirrorArray(dotMap, horizontal);
    }

    public void activateGunMode(Player player) {
        player.gunMode = true;
        player.ammoCounter = 3;
    }

    public void shootBullet(Player player) {
        player.bulletX = player.x + 20;
        player.bulletY = player.y + 20;
        player.bulletDir = player.dir;
        player.bulletActive = true;
    }

    // Game logic and movement update (Server-side only in this model)
    void updateGame() {
        if (!isServer) return; // Only server updates game logic

        // Update player positions based on their directions
        for (Player player : players) {
            int newX = player.x;
            int newY = player.y;

            // Move based on direction
            if (player.dir == 0) newX -= 3;
            else if (player.dir == 2) newX += 3;
            else if (player.dir == 4) newY -= 3;
            else if (player.dir == 6) newY += 3;

            // Check collision with maze
            int row = (newY + tileSize / 2) / tileSize;
            int col = (newX + tileSize / 2) / tileSize;

            if (maze[row][col] == 0) {
                player.x = newX;
                player.y = newY;
            }
        }


        // Targets the players (officers target the closest player, or a specific one)
        // For simplicity, let's make officers target the first player in the list
        if (!players.isEmpty()) {
            Player targetPlayer = players.get(0); // Example: target the first player
            Ace.setTarget(targetPlayer.x, targetPlayer.y);
            Stephane.setTarget(targetPlayer.x, targetPlayer.y);
            Jackson .setTarget(targetPlayer.x, targetPlayer.y);
            DonutMan.setTarget(targetPlayer.x, targetPlayer.y);
            if (bossLevel && boss != null) {
                boss.setTarget(targetPlayer.x, targetPlayer.y);
                boss.move(maze);
            }
        }

        // Collects Money or Money Bag
        for (Player player : players) {
            int row = (player.y + tileSize / 2) / tileSize;
            int col = (player.x + tileSize / 2) / tileSize;

            if (dotMap[row][col] == 1) {
                dotMap[row][col] = 0;
                player.score += 10;
                playSound(new File("ding.wav"));
            } else if (dotMap[row][col] == 2) {
                dotMap[row][col] = 0;
                player.score += 50;
                playSound(new File("moneybagsound.wav"));
                player.bribeMode = true;
                player.bribeTimer = 500;
            } else if (dotMap[row][col] == 3) {
                dotMap[row][col] = 0;
                playSound(new File("gunCock.wav"));
                activateGunMode(player);
                for (int i = 0; i < gunSpawnPositions.length; i++) {
                    if (gunSpawnPositions[i][0] == row && gunSpawnPositions[i][1] == col) {
                        gunRespawnTimer[i] = 220;
                        break;
                    }
                }
            } else if (dotMap[row][col] == 4) {
                dotMap[row][col] = 0;
                playSound(new File("healthUp.wav"));
                player.lives += 1;
                for (int i = 0; i < healthSpawnPositions.length; i++) {
                    if (healthSpawnPositions[i][0] == row && healthSpawnPositions[i][1] == col) {
                        healthRespawnTimer[i] = 220;
                        break;
                    }
                }
            }
        }


        //alerts you that the bribe mode is running out
        for (Player player : players) {
            if (player.bribeMode) {
                player.bribeTimer--;
                if (player.bribeTimer == 50) {
                    playSound(new File("tiktok2.wav"));
                }
                if (player.bribeTimer <= 0) {
                    player.bribeMode = false;
                }
            }
        }

        // Update bullets
        for (Player player : players) {
            if (player.bulletActive) {
                switch (player.bulletDir) {
                    case 0:
                        player.bulletX -= 10;
                        break; // Left
                    case 2:
                        player.bulletX += 10;
                        break; // Right
                    case 4:
                        player.bulletY -= 10;
                        break; // Up
                    case 6:
                        player.bulletY += 10;
                        break; // Down
                }
                // Turn off if off screen
                if (player.bulletX < 0 || player.bulletX > getWidth() || player.bulletY < 0 || player.bulletY > getHeight()) {
                    player.bulletActive = false;
                }
            }
        }

        // update the level when all money is collected (server-side decision)
        if (allMoneyCollected()) {
            level += 1;
            if (level == 2) {
                showLevelUp = true;
                levelUpStartTime = System.currentTimeMillis();
                playSound(new File("levelUp.wav"));
                backgroundFlipped = true;
                horizontal = true;
                // Reset player positions for the new level
                for (Player player : players) {
                    player.x = 385;
                    player.y = 180;
                }
                Ace = new Officer("Ace", "Red Cop Car.png", 90, 120, AIType.CHASER);
                Stephane  = new Officer("Stephane",  "Pink Cop Car.png", 400, 120, AIType.AMBUSHER);
                Jackson   = new Officer("Jackson", "White Cop Car.png", 320, 285, AIType.CHASER);
                DonutMan  = new Officer("DonutMan",  "Donut Cop Car.png", 300, 400, AIType.AMBUSHER);
                initMoney();
                mirrorMazeAndDots(); // mirrors the maze and money

            } else if (level == 3) {
                showBossFight = true;
                playSound(new File("bossFight.wav"));
                bossLevel = true;
                bossFightStartTime = System.currentTimeMillis();
                // Reset player positions for the boss level
                for (Player player : players) {
                    player.x = 70;
                    player.y = 30;
                }
                boss = new Boss(380, 350); // Spawns boss

                dotMap[4][19] = 3; // make 3 equal to the gun
                dotMap[20][17] = 4; //make 4 equal to health
                dotMap[12][7] = 3;
                dotMap[18][2] = 4;

            }
        }

        // Move officers
        Ace.move(maze);
        Stephane.move(maze);
        Jackson.move(maze);
        DonutMan.move(maze);

        // Check for collisions between players and officers/boss
        for (Player player : players) {
            checkCollision(player, Ace);
            checkCollision(player, Stephane);
            checkCollision(player, Jackson);
            checkCollision(player, DonutMan);

            if (bossLevel && boss != null) {
                checkCollision(player, boss); // Check player collision with boss
            }

            // Check for bullet collision with boss
            if (bossLevel && boss != null && player.bulletActive) {
                Rectangle bossRect = new Rectangle(boss.x, boss.y, 20, 20);
                Rectangle bulletRect = new Rectangle(player.bulletX, player.bulletY, 8, 8);

                if (bulletRect.intersects(bossRect)) {
                    boss.takeDamage();
                    player.bulletActive = false;
                    player.score += 50;
                    playSound(new File("hitBoss.wav"));

                    if (boss.isDefeated()) { // This calls a public method, which is fine
                        playSound(new File("bossDefeated.wav"));
                        // Handle game win for all players
                        String winningNames = players.stream()
                                .map(p -> "Player " + p.id + ": $" + p.score)
                                .collect(Collectors.joining(", "));

                        JOptionPane.showMessageDialog(this, "Boss defeated! Game Over!\nWinning players and scores:\n" + winningNames);
                        System.exit(0); // Exit the server
                    }
                }
            }

            // Check for bullet collision with officers
            if (player.bulletActive) {
                checkBulletCollisionWithOfficer(player, Ace);
                checkBulletCollisionWithOfficer(player, Stephane);
                checkBulletCollisionWithOfficer(player, Jackson);
                checkBulletCollisionWithOfficer(player, DonutMan);
            }
        }


        // Check for gun respawn
        if (level == 3) {
            for (int i = 0; i < gunRespawnTimer.length; i++) {
                if (gunRespawnTimer[i] > 0) {
                    gunRespawnTimer[i]--; // Decrement the respawn timer
                } else if (gunRespawnTimer[i] == 0) {
                    int gunRow = gunSpawnPositions[i][0];
                    int gunCol = gunSpawnPositions[i][1];
                    dotMap[gunRow][gunCol] = 3; // Respawn gun power-up
                }
            }
        }

        // Check for health respawn
        if (level == 3) {
            for (int i = 0; i < healthRespawnTimer.length; i++) {
                if (healthRespawnTimer[i] > 0) {
                    healthRespawnTimer[i]--; // Decrement the respawn timer
                } else if (healthRespawnTimer[i] == 0) {
                    int healthRow = healthSpawnPositions[i][0];
                    int healthCol = healthSpawnPositions[i][1];
                    dotMap[healthRow][healthCol] = 4; // Respawn health power-up
                }
            }
        }

    }

    // Handle collision between a player and an Officer (Cop Car)
    void checkCollision(Player player, Officer officer) {
        Rectangle playerRect = new Rectangle(player.x, player.y, 16, 16);
        Rectangle officerRect = new Rectangle(officer.x, officer.y, 16, 16);

        if (playerRect.intersects(officerRect)) {
            if (player.bribeMode) {
                // --- NEW FIXED BRIBE BEHAVIOR ---
                // teleport them back to a clean grid cell
                int gridRow = 5, gridCol = 1;            // pick a valid empty cell
                officer.x = gridCol * tileSize;
                officer.y = gridRow * tileSize;
                player.score -= 20;
                playSound(new File("pacman_eatghost.wav"));

                // force immediate chase-direction
                officer.dir = officer.chooseDirection(maze);
                return;
            } else {
                player.lives--;
                if (player.lives <= 0) {
                    // Handle player death and potential game over
                    players.remove(player); // Remove the dead player
                    // Check if any players are left
                    if (players.isEmpty()) {
                        playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));

                        // Handle game over for all players
                        String name = JOptionPane.showInputDialog(this, "Game Over! No players left.\nEnter your name for the leaderboard:");
                        if (name == null || name.trim().isEmpty()) name = "Anonymous";

                        List<String[]> leaderboard = loadLeaderboard("leaderboard.txt");
                        // For multiplayer, you might want to save the scores of all players who participated
                        // For simplicity here, we'll just save the score of the last player
                        // You could also sum scores or save each player's score individually
                        leaderboard.add(new String[]{name, String.valueOf(player.score)});

                        leaderboard.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
                        if (leaderboard.size() > 5) leaderboard = leaderboard.subList(0, 5);

                        saveLeaderboard(leaderboard, "leaderboard.txt");

                        StringBuilder lbText = new StringBuilder("LEADERBOARD:\n");
                        for (int i = 0; i < leaderboard.size(); i++) {
                            lbText.append((i + 1) + ". " + leaderboard.get(i)[0] + " - $" + leaderboard.get(i)[1] + "\n");
                        }
                        JOptionPane.showMessageDialog(this, lbText.toString());

                        System.exit(0); // Exit the server
                    } else {
                        playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));
                        // Respawn the player (if desired in multiplayer) or just remove them
                        // For simplicity, let's just remove them in this example
                    }
                } else {
                    playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));
                    // Respawn the player
                    if (level == 1) {
                        player.x = 15;
                        player.y = 200;
                    } else {
                        player.x = 385;
                        player.y = 180;
                    }
                }
            }
        }
    }

    // Handle collision between a player and the Boss
    void checkCollision(Player player, Boss boss) {
        Rectangle playerRect = new Rectangle(player.x, player.y, 16, 16);
        Rectangle bossRect = new Rectangle(boss.x, boss.y, 20, 20);

        if (playerRect.intersects(bossRect)) {
            player.lives--;
            if (player.lives <= 0) {
                // Handle player death and potential game over
                players.remove(player); // Remove the dead player
                if (players.isEmpty()) {
                    playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));

                    String name = JOptionPane.showInputDialog(this, "Game Over! No players left.\nEnter your name for the leaderboard:");
                    if (name == null || name.trim().isEmpty()) name = "Anonymous";

                    List<String[]> leaderboard = loadLeaderboard("leaderboard.txt");
                    leaderboard.add(new String[]{name, String.valueOf(player.score)}); // Save the last player's score

                    leaderboard.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
                    if (leaderboard.size() > 5) leaderboard = leaderboard.subList(0, 5);

                    saveLeaderboard(leaderboard, "leaderboard.txt");

                    StringBuilder lbText = new StringBuilder("LEADERBOARD:\n");
                    for (int i = 0; i < leaderboard.size(); i++) {
                        lbText.append((i + 1) + ". " + leaderboard.get(i)[0] + " - $" + leaderboard.get(i)[1] + "\n");
                    }
                    JOptionPane.showMessageDialog(this, lbText.toString());

                    System.exit(0); // Exit the server
                } else {
                    playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));
                }
            } else {
                playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));
                // Respawn the player
                if (level == 1) {
                    player.x = 15;
                    player.y = 200;
                } else {
                    player.x = 385;
                    player.y = 180;
                }
            }
        }
    }

    // Handle bullet collision with an Officer
    void checkBulletCollisionWithOfficer(Player player, Officer officer) {
        if (!player.bulletActive) return;

        Rectangle officerRect = new Rectangle(officer.x, officer.y, 16, 16);
        Rectangle bulletRect = new Rectangle(player.bulletX, player.bulletY, 8, 8);

        if (bulletRect.intersects(officerRect)) {
            // Reset officer to spawn point
            if (officer.name.equals("Ace")) {
                officer.x = aceSpawn.x;
                officer.y = aceSpawn.y;
            } else if (officer.name.equals("Stephane")) {
                officer.x = stephaneSpawn.x;
                officer.y = stephaneSpawn.y;
            } else if (officer.name.equals("Jackson")) {
                officer.x = jacksonSpawn.x;
                officer.y = jacksonSpawn.y;
            } else if (officer.name.equals("DonutMan")) {
                officer.x = donutSpawn.x;
                officer.y = donutSpawn.y;
            }

            player.bulletActive = false;
            playSound(new File("pacman_eatghost.wav"));
            player.score += 50;
        }
    }

    // Method to remove a player when their client disconnects
    private void removePlayerByChannel(SocketChannel channel) {
        // Find the player associated with this channel and remove them
        // In a real implementation, you would likely map channels to player IDs.
        // For this basic example, we'll iterate through players and try to find a match
        // based on some criteria or assume a simple scenario.
        // A more robust approach involves a dedicated PlayerManager on the server.

        // This is a placeholder and needs to be improved for accurate player removal.
        // You might need to store a mapping of SocketChannel to Player ID on the server.
        // For now, let's just remove the player with the highest ID (assuming IDs are assigned sequentially)
        if (!players.isEmpty()) {
            int highestId = -1;
            Player playerToRemove = null;
            for (Player player : players) {
                if (player.id > highestId) {
                    highestId = player.id;
                    playerToRemove = player;
                }
            }
            if (playerToRemove != null) {
                players.remove(playerToRemove);
                System.out.println("Removed player with ID: " + playerToRemove.id);
            }
        }
    }


    // Draw the game
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        if (backgroundFlipped) {
            g.drawImage(flippedBackgroundImage, 0, 0, getWidth(), getHeight(), null);
        } else {
            g.drawImage(backgroundImage, 0, 0, getWidth(), getHeight(), null);
        }


        if (inStartMenu) {
            // Title screen
            g.setColor(Color.YELLOW);
            g.setFont(new Font("Arial", Font.BOLD, 36));
            String title = "Robber vs. Cops";
            int titleWidth = g.getFontMetrics().stringWidth(title);
            g.drawString(title, (getWidth() - titleWidth) / 2, getHeight() / 2 - 50);

            g.setFont(new Font("Arial", Font.BOLD, 18));
            String prompt = "Press ENTER to start";
            int promptWidth = g.getFontMetrics().stringWidth(prompt);
            g.drawString(prompt, (getWidth() - promptWidth) / 2, getHeight() / 2);

            String leaderboardPrompt = "Press L to view leaderboard";
            int leaderboardPromptWidth = g.getFontMetrics().stringWidth(leaderboardPrompt);
            g.drawString(leaderboardPrompt, (getWidth() - leaderboardPromptWidth) / 2, getHeight() / 2 + 30);

            return;
        }

        // Drawing money stacks and money bags
        for (int row = 0; row < dotMap.length; row++) {
            for (int col = 0; col < dotMap[0].length; col++) {
                int x = col * tileSize;
                int y = row * tileSize;

                if (dotMap[row][col] == 1) {
                    g.drawImage(moneySprite, x + 2, y + 2, 16, 16, null);
                }
                else if (dotMap[row][col] == 2 && moneyBagImage != null) {
                    g.drawImage(moneyBagImage, x + 2, y + 2, 30, 30, null);
                }
                else if (dotMap[row][col] == 3 && gunPowerUp != null) {
                    g.drawImage(gunPowerUp, x + 2, y + 2, 30, 30, null);
                }
                else if (dotMap[row][col] == 4 && healthPowerUp != null) {
                    g.drawImage(healthPowerUp, x + 2, y + 2, 30, 20, null);
                }
            }
        }

        // Draw all players
        for (Player player : players) {
            // You'll likely need different sprites or colors for different players
            player.draw(g, robberSprite); // Using the same sprite for now
        }


        // Draw Officers (Cop Cars)
        // Note: Bribe mode is now per-player, so you'd need to check bribeMode for each player
        // when drawing officers. For simplicity, using the server's bribeMode state for now.
        Ace.draw(g, bribeMode);
        Stephane.draw(g, bribeMode);
        Jackson.draw(g, bribeMode);
        DonutMan.draw(g, bribeMode);

        if (bossLevel && boss != null) {
            boss.draw(g, bribeMode); // Again, using server's bribeMode
        }

        // Draw HUD
        g.setColor(Color.YELLOW);
        g.setFont(new Font("Arial", Font.BOLD, 14));
        // Display individual player scores and lives
        int hudY = 15;
        for (Player player : players) {
            g.drawString("Player " + player.id + " Money: $" + player.score + " Lives: " + player.lives, 10, hudY);
            hudY += 20;
        }


        String levelText = "Level: " + level;
        int levelTextWidth = g.getFontMetrics().stringWidth(levelText);
        g.drawString(levelText, (getWidth() - levelTextWidth) / 2, 15);

        if (showLevelUp) {
            long elapsed = System.currentTimeMillis() - levelUpStartTime;
            if (elapsed < LEVEL_UP_DURATION) {
                g.setFont(new Font("Arial", Font.BOLD, 48));
                g.setColor(Color.YELLOW);
                String text = "LEVEL UP!";
                FontMetrics fm = g.getFontMetrics();
                int textWidth = fm.stringWidth(text);
                g.drawString(text, (getWidth() - textWidth) / 2, getHeight() / 2);
            } else {
                showLevelUp = false;
            }
        }

        if (showBossFight) {
            long elapsed = System.currentTimeMillis() - bossFightStartTime;
            if (elapsed < BOSS_FIGHT_DURATION) {
                g.setFont(new Font("Arial", Font.BOLD, 48));
                g.setColor(Color.RED);
                String text = "BOSS FIGHT!";
                FontMetrics fm = g.getFontMetrics();
                int textWidth = fm.stringWidth(text);
                g.drawString(text, (getWidth() - textWidth) / 2, getHeight() / 2);
            } else {
                showBossFight = false;
            }
        }
    }

    // Handle key presses (Client-side sends input to server)
    @Override
    public void keyPressed(KeyEvent e) {
        if (inStartMenu && e.getKeyCode() == KeyEvent.VK_ENTER) {
            showMultiplayerOptions(); // Show multiplayer options
        } else if (e.getKeyCode() == KeyEvent.VK_L) {
            viewLeaderboard(); // Show the leaderboard
        } else if (localPlayer != null && localPlayer.id != -1) { // Only send input if we have a local player with assigned ID
            int key = e.getKeyCode();
            int newDir = -1;
            if (key == KeyEvent.VK_LEFT) newDir = 0;
            if (key == KeyEvent.VK_RIGHT) newDir = 2;
            if (key == KeyEvent.VK_UP) newDir = 4;
            if (key == KeyEvent.VK_DOWN) newDir = 6;

            if (newDir != -1) {
                // Send movement input to the server
                sendInputToServer(0, newDir); // 0 for movement message type
            }

            if (key == KeyEvent.VK_SPACE && localPlayer.gunMode && localPlayer.ammoCounter > 0) {
                // Send shoot input to the server
                sendInputToServer(1, 0); // 1 for shoot message type, value is not used here
            }
        }
    }


    public void keyReleased(KeyEvent e) {}
    public void keyTyped(KeyEvent e) {}

    // Play a short sound in a separate thread
    private void playSound(File soundFile) {
        new Thread(() -> {
            try {
                Clip clip = AudioSystem.getClip();
                clip.open(AudioSystem.getAudioInputStream(soundFile));
                clip.start();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    // Play two death sounds sequentially
    private void playDeathSounds(File firstSound, File secondSound) {
        new Thread(() -> {
            try {
                Clip clip1 = AudioSystem.getClip();
                clip1.open(AudioSystem.getAudioInputStream(firstSound));
                clip1.start();
                Thread.sleep(clip1.getMicrosecondLength() / 1000);

                Clip clip2 = AudioSystem.getClip();
                clip2.open(AudioSystem.getAudioInputStream(secondSound));
                clip2.start();
                Thread.sleep(clip2.getMicrosecondLength() / 1000);

            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    // Main method to launch the game window
    public static void main(String[] args) {
        JFrame frame = new JFrame("PacMan Style Game");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setResizable(false);
        frame.add(new PacManStyleGame());
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }
}