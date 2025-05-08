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
import java.util.Scanner;
import java.util.logging.Logger;
import java.util.logging.Level;

// AI types for each cop’s behavior
enum AIType {CHASER, AMBUSHER}

// Enum to manage the different states of the game
enum GameState { START_MENU, CHARACTER_SELECT, PLAYING, GAME_OVER, RESTART }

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
        if (row >= 0 && row < maze.length && col >= 0 && col < maze[0].length && maze[row][col] == 0) { // Added bounds check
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
        // Added bounds check
        if (row < 0 || row >= maze.length || col < 0 || col >= maze[0].length) return false;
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


class Character {
    String name;
    String type;
    private String ability;
    private String imagePath;

    public Character(String name, String type, String ability, String imagePath) {
        this.name = name;
        this.type = type;
        this.ability = ability;
        this.imagePath = imagePath;
    }

    public void displayInfo() {
        System.out.println("\nName: " + name);
        System.out.println("Type: " + type);
        System.out.println("Special Ability: " + ability);
        showImage();
    }

    public void showImage() {
        JFrame frame = new JFrame(name);
        ImageIcon icon = new ImageIcon(imagePath);
        JLabel label = new JLabel(icon);
        frame.add(label);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.pack();
        frame.setVisible(true);
    }
    public void playDeathSequence() {
        new Thread(() -> {
            try {
                Clip clip = AudioSystem.getClip();
                clip.open(AudioSystem.getAudioInputStream(new File("zombie death.wav")));
                clip.start();
                Thread.sleep(clip.getMicrosecondLength() / 1000);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

}
    class Game {
     static void main(String[] args) {
        Character zomboy = new Character("Zomboy", "Undead Brawler", "Rage Bite", "Zomboy.png");
        Character zomgirl = new Character("Zomgirl", "Undead Sorceress", "Dark Charm", "Zomgirl.png");

        Character[] characters = { zomboy, zomgirl };

        System.out.println("Choose your character:");
        for (int i = 0; i < characters.length; i++) {
            System.out.println((i + 1) + ". " + characters[i].name + " (" + characters[i].type + ")");
        }

        Scanner scanner = new Scanner(System.in);
        int choice = -1;

        while (choice < 1 || choice > characters.length) {
            System.out.print("Enter the number of your choice: ");
            if (scanner.hasNextInt()) {
                choice = scanner.nextInt();
            } else {
                scanner.next(); // discard invalid input
            }
        }

        characters[choice - 1].displayInfo();
    }
}

class Boss extends Officer {
    public int health = 5; // Private access

    public Boss(int startX, int startY) {
        super("Tenpenny", "Cop Car (Black Boss Car).png", startX, startY, AIType.CHASER);
    }

    // Public getter for health
    public int getHealth() {
        return health;
    }

    @Override
    public void move(int[][] maze) {
        // 0) Recompute direction toward the player every tick:
        this.dir = chooseDirection(maze);

        int speed = 2;
        int nextX = x, nextY = y;
        if (dir == 0) nextX -= speed;
        else if (dir == 1) nextX += speed;
        else if (dir == 2) nextY -= speed;
        else if (dir == 3) nextY += speed;

        int row = (nextY + tileSize / 2) / tileSize;
        int col = (nextX + tileSize / 2) / tileSize;
        if (row >= 0 && row < maze.length && col >= 0 && col < maze[0].length && maze[row][col] == 0) { // Added bounds check
            x = nextX;
            y = nextY;
        } else {
            // if blocked, pick another chase direction immediately
            this.dir = chooseDirection(maze);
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

    // Single-player game state variables
    int playerX, playerY, playerDir;
    int score = 0;
    int lives = 3;
    boolean bribeMode = false;
    int bribeTimer = 0;
    boolean gunMode = false;
    int ammoCounter = 0;
    boolean bulletActive = false;
    int bulletX, bulletY;
    int bulletDir;


    // Game State
    private GameState currentState = GameState.START_MENU;

    // Character Selection variables
    private String[] characterSpritePaths = {"joe.png", "character2.png", "character3.png", "zomboy.png","zomgirl.png"}; // Add your character sprite paths here
    private BufferedImage[] characterSprites;
    private int selectedCharacterIndex = 0;


    int tileSize = 20;

    // Maze and dot map arrays
    int[][] maze = new int[23][23];
    int[][] dotMap = new int[23][23];
    // Store the initial maze and dot map for restarting
    private int[][] initialMaze = new int[23][23];
    private int[][] initialDotMap = new int[23][23];


    int level = 1;
    boolean horizontal = false; // Keep track of the initial orientation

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

    // Store initial officer positions for restarting
    private Point initialAceSpawn = new Point(80, 90);
    private Point initialStephaneSpawn = new Point(120, 400);
    private Point initialJacksonSpawn = new Point(400, 100);
    private Point initialDonutSpawn = new Point(400, 350);

    // Leaderboard & dialogs
    private JDialog leaderboardDialog;
    private boolean leaderboardOpen = false;

    // ─── new controller fields ───────────────────────────────────────────────
    private Controller xboxController;
    private Component xAxis, yAxis, pov, startButton, viewLbButton, rbButton, xButton;
    private boolean lbWasDown = false;     // to detect edge-trigger
    // NEW: track previous state of Start button
    private boolean prevStartDown = false;
    private boolean prevRbDown = false;
    private boolean prevXButtonDown = false;  // track X button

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

        // Store initial maze and dot map
        for (int i = 0; i < maze.length; i++) {
            System.arraycopy(maze[i], 0, initialMaze[i], 0, maze[i].length);
            System.arraycopy(dotMap[i], 0, initialDotMap[i], 0, dotMap[i].length);
        }

        // Load character sprites
        characterSprites = new BufferedImage[characterSpritePaths.length];
        for (int i = 0; i < characterSpritePaths.length; i++) {
            try {
                characterSprites[i] = ImageIO.read(new File(characterSpritePaths[i]));
            } catch (IOException e) {
                e.printStackTrace();
                // Handle missing sprite, maybe use a default
            }
        }


        // Initialize single player position and direction
        playerX = 15;
        playerY = 200;
        playerDir = 0; // Default direction

        // ── SUPPRESS JINPUT LOGGING ─────────────────────────────
        Logger jinputLog = Logger.getLogger("net.java.games.input");
        jinputLog.setLevel(Level.OFF);
        jinputLog.setUseParentHandlers(false);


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
            viewLbButton = xboxController.getComponent(Component.Identifier.Button._4);
            rbButton = xboxController.getComponent(Component.Identifier.Button._5);
            xButton=xboxController.getComponent(Component.Identifier.Button._2); // X button

        } else {
            System.out.println("No gamepad found; using keyboard only.");
        }

        // Initialize Officers
        Ace = new Officer("Ace", "Red Cop Car.png", initialAceSpawn.x, initialAceSpawn.y, AIType.CHASER);
        Stephane  = new Officer("Stephane",  "Pink Cop Car.png", initialStephaneSpawn.x, initialStephaneSpawn.y, AIType.AMBUSHER);
        Jackson   = new Officer("Jackson", "White Cop Car.png", initialJacksonSpawn.x, initialJacksonSpawn.y, AIType.CHASER);
        DonutMan  = new Officer("DonutMan",  "Donut Cop Car.png", initialDonutSpawn.x, initialDonutSpawn.y, AIType.AMBUSHER);

        timer = new Timer(40, this);
        timer.start(); // Start timer immediately to handle menu and game states
        playSound(new File("start.wav"));
    }

    // Load Cops vs. Robbers sprites
    void loadResources() {
        try {
            robberSprite = ImageIO.read(new File("joe.png")); // Default sprite
            moneySprite = ImageIO.read(new File("moneystack.png"));
            backgroundImage = ImageIO.read(new File("citybackground.png"));
            flippedBackgroundImage = ImageIO.read(new File("flippedcitybackground.png"));
            moneyBagImage = ImageIO.read(new File("moneybag.png"));
            bossSprite = ImageIO.read(new File("Cop Car (Black Boss Car).png"));
            gunPowerUp = ImageIO.read(new File("gunpowerup.png"));
            healthPowerUp = ImageIO.read(new File("food.png")); //STILL NEEDS WORK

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
        if (!leaderboardOpen) {
            List<String[]> list = loadLeaderboard("leaderboard.txt");
            StringBuilder html = new StringBuilder("<html><body style='font-family:arial;'>");
            for (int i=0;i<list.size();i++) {
                html.append(String.format("%d. %s — $%s<br>", i+1, list.get(i)[0], list.get(i)[1]));
            }
            html.append("</body></html>");

            leaderboardDialog = new JDialog(
                    SwingUtilities.getWindowAncestor(this),
                    "Leaderboard",
                    Dialog.ModalityType.MODELESS
            );
            leaderboardDialog.getContentPane().add(new JLabel(html.toString()));
            leaderboardDialog.pack();
            leaderboardDialog.setLocationRelativeTo(this);
            leaderboardDialog.setVisible(true);

            leaderboardOpen = true;
        } else {
            leaderboardDialog.dispose();
            leaderboardOpen = false;
        }
    }


    private void handleGameOver() {
        // This method will handle the blocking operations (dialogs)
        SwingUtilities.invokeLater(() -> {
            JOptionPane.showMessageDialog(this, "Game Over!\nYour score: $" + score);

            String name = JOptionPane.showInputDialog(this, "Enter your name for the leaderboard:");
            if (name == null || name.trim().isEmpty()) name = "Anonymous";

            List<String[]> leaderboard = loadLeaderboard("leaderboard.txt");
            leaderboard.add(new String[]{name, String.valueOf(score)});

            leaderboard.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
            if (leaderboard.size() > 5) leaderboard = leaderboard.subList(0, 5);

            saveLeaderboard(leaderboard, "leaderboard.txt");

            StringBuilder lbText = new StringBuilder("LEADERBOARD:\n");
            for (int i = 0; i < leaderboard.size(); i++) {
                lbText.append((i + 1) + ". " + leaderboard.get(i)[0] + " - $" + leaderboard.get(i)[1] + "\n");
            }
            JOptionPane.showMessageDialog(this, lbText.toString());

            // After dialogs are closed, transition to RESTART state
            currentState = GameState.RESTART;
        });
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

    // Method to reset the game state to its initial condition
    private void resetGame() {
        // Reset player state
        playerX = 15;
        playerY = 200;
        playerDir = 0;
        score = 0;
        lives = 3; // Reset lives to 3
        bribeMode = false;
        bribeTimer = 0;
        gunMode = false;
        ammoCounter = 0;
        bulletActive = false;
        bulletX = 0;
        bulletY = 0;
        bulletDir = 0;

        // Reset level and background
        level = 1;
        backgroundFlipped = false;
        horizontal = false;
        bossLevel = false;
        boss = null; // Ensure boss is null for non-boss levels

        // Reset maze and dot map to initial state
        for (int i = 0; i < initialMaze.length; i++) {
            System.arraycopy(initialMaze[i], 0, maze[i], 0, initialMaze[i].length);
            System.arraycopy(initialDotMap[i], 0, dotMap[i], 0, initialDotMap[i].length);
        }

        // Reset officer positions
        Ace = new Officer("Ace", "Red Cop Car.png", initialAceSpawn.x, initialAceSpawn.y, AIType.CHASER);
        Stephane  = new Officer("Stephane",  "Pink Cop Car.png", initialStephaneSpawn.x, initialStephaneSpawn.y, AIType.AMBUSHER);
        Jackson   = new Officer("Jackson", "White Cop Car.png", initialJacksonSpawn.x, initialJacksonSpawn.y, AIType.CHASER);
        DonutMan  = new Officer("DonutMan",  "Donut Cop Car.png", initialDonutSpawn.x, initialDonutSpawn.y, AIType.AMBUSHER);


        // Reset power-up timers
        for (int i = 0; i < gunRespawnTimer.length; i++) {
            gunRespawnTimer[i] = 0;
        }
        for (int i = 0; i < healthRespawnTimer.length; i++) {
            healthRespawnTimer[i] = 0;
        }

        // Reset level transition flags
        showLevelUp = false;
        showBossFight = false;

        // Load the selected character's sprite
        try {
            robberSprite = ImageIO.read(new File(characterSpritePaths[selectedCharacterIndex]));
        } catch (IOException e) {
            e.printStackTrace();
            // Fallback to default sprite if loading fails
            try {
                robberSprite = ImageIO.read(new File("joe.png"));
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        }


        // Transition to the PLAYING state
        currentState = GameState.PLAYING;
    }


    @Override
    public void actionPerformed(ActionEvent e) {
        // 1) Open/Close Leaderboard on The Menu
        if (xboxController != null) {
            xboxController.poll();
            boolean lbDown = (viewLbButton != null && viewLbButton.getPollData() == 1.0f);
            if (lbDown && !lbWasDown) viewLeaderboard();
            lbWasDown = lbDown;

            // --- NEW: handle Start button as ENTER ---
            boolean startDown = (startButton != null && startButton.getPollData() == 1.0f);
            if (!prevStartDown && startDown) {
                if (currentState == GameState.START_MENU) {
                    currentState = GameState.CHARACTER_SELECT;
                } else if (currentState == GameState.CHARACTER_SELECT) {
                    resetGame();
                }
            }
            prevStartDown = startDown;

            // Handle X button for shooting
            boolean xDown = (xButton!=null && xButton.getPollData()==1.0f);
            if (!prevXButtonDown && xDown && currentState==GameState.PLAYING && gunMode && ammoCounter>0) {
                shootBullet(); ammoCounter--; if(ammoCounter==0) gunMode=false; playSound(new File("gunshot.wav"));
            }
            prevXButtonDown = xDown;

            // Handle D-pad input during character selection
            if (currentState == GameState.CHARACTER_SELECT && pov != null) {
                float povDir = pov.getPollData();

                if (povDir == Component.POV.LEFT) {
                    // Move to the previous character (wraps around to last)
                    selectedCharacterIndex = (selectedCharacterIndex - 1 + characterSprites.length) % characterSprites.length;

                } else if (povDir == Component.POV.RIGHT) {
                    // Move to the next character (wraps around to first)
                    selectedCharacterIndex = (selectedCharacterIndex + 1) % characterSprites.length;
                }
            }

            // --- NEW: map analog sticks to movement in PLAYING ---
            if (currentState == GameState.PLAYING) {
                float x = xAxis.getPollData();
                float y = yAxis.getPollData();
                if (x < -0.5f) playerDir = 0;
                else if (x >  0.5f) playerDir = 2;
                if (y < -0.5f) playerDir = 4;
                else if (y >  0.5f) playerDir = 6;

                // ← NEW: POV (d-pad) support:
                if (pov != null) {
                    float povDir = pov.getPollData();
                    if (povDir == Component.POV.LEFT)  playerDir = 0;
                    else if (povDir == Component.POV.RIGHT) playerDir = 2;
                    else if (povDir == Component.POV.UP)    playerDir = 4;
                    else if (povDir == Component.POV.DOWN)  playerDir = 6;
                }
            }

            // RB to reset on game over/restart
            boolean rbDown = (rbButton != null && rbButton.getPollData() == 1.0f);
            if (!prevRbDown && rbDown && (currentState == GameState.GAME_OVER || currentState == GameState.RESTART)) {
                currentState = GameState.CHARACTER_SELECT;
            }
            prevRbDown = rbDown;

        }

        // existing switch for game states
        switch (currentState) {
            case START_MENU: break;
            case CHARACTER_SELECT: break;
            case PLAYING: updateGame(); break;
            case GAME_OVER: break;
            case RESTART: break;
        }
        repaint();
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

    public void activateGunMode() {
        gunMode = true;
        ammoCounter = 3;
    }

    public void shootBullet() {
        bulletX = playerX + 20;
        bulletY = playerY + 20;
        bulletDir = playerDir;
        bulletActive = true;
    }

    // Game logic and movement update (Single-player)
    void updateGame() {

        // System.out.println("updateGame(): Starting."); // Debug

        // Update player position based on direction
        // System.out.println("updateGame(): Updating player position."); // Debug
        int newX = playerX;
        int newY = playerY;

        // Move based on direction
        if (playerDir == 0) newX -= 3;
        else if (playerDir == 2) newX += 3;
        else if (playerDir == 4) newY -= 3;
        else if (playerDir == 6) newY += 3;

        // Check collision with maze
        int row = (newY + tileSize / 2) / tileSize;
        int col = (newX + tileSize / 2) / tileSize;

        if (row >= 0 && row < maze.length && col >= 0 && col < maze[0].length && maze[row][col] == 0) { // Added bounds check
            playerX = newX;
            playerY = newY;
        }
        // System.out.println("updateGame(): Finished updating player position."); // Debug


        // Targets the players (officers target the closest player, or a specific one)
        // System.out.println("updateGame(): Updating officer targets."); // Debug
        Ace.setTarget(playerX, playerY);
        Stephane.setTarget(playerX, playerY);
        Jackson .setTarget(playerX, playerY);
        DonutMan.setTarget(playerX, playerY);
        if (bossLevel && boss != null) {
            boss.setTarget(playerX, playerY);
            boss.move(maze);
        }
        // System.out.println("updateGame(): Finished updating officer targets."); // Debug


        // Collects Money or Money Bag
        // System.out.println("updateGame(): Checking money collection."); // Debug
        row = (playerY + tileSize / 2) / tileSize;
        col = (playerX + tileSize / 2) / tileSize;

        if (row >= 0 && row < dotMap.length && col >= 0 && col < dotMap[0].length) { // Added bounds check
            if (dotMap[row][col] == 1) {
                dotMap[row][col] = 0;
                score += 10;
                playSound(new File("ding.wav"));
            } else if (dotMap[row][col] == 2) {
                dotMap[row][col] = 0;
                score += 50;
                playSound(new File("moneybagsound.wav"));
                bribeMode = true;
                bribeTimer = 500;
            } else if (dotMap[row][col] == 3) {
                dotMap[row][col] = 0;
                playSound(new File("gunCock.wav"));
                activateGunMode();
                for (int i = 0; i < gunSpawnPositions.length; i++) {
                    if (gunSpawnPositions[i][0] == row && gunSpawnPositions[i][1] == col) {
                        gunRespawnTimer[i] = 220;
                        break;
                    }
                }
            } else if (dotMap[row][col] == 4) {
                dotMap[row][col] = 0;
                playSound(new File("healthUp.wav"));
                lives += 1;
                for (int i = 0; i < healthSpawnPositions.length; i++) {
                    if (healthSpawnPositions[i][0] == row && healthSpawnPositions[i][1] == col) {
                        healthRespawnTimer[i] = 220;
                        break;
                    }
                }
            }
        }
        // System.out.println("updateGame(): Finished checking money collection."); // Debug


        //alerts you that the bribe mode is running out
        // System.out.println("updateGame(): Checking bribe timers."); // Debug
        if (bribeMode) {
            bribeTimer--;
            if (bribeTimer == 50) {
                playSound(new File("tiktok2.wav"));
            }
            if (bribeTimer <= 0) {
                bribeMode = false;
            }
        }
        // System.out.println("updateGame(): Finished checking bribe timers."); // Debug


        // Update bullets
        // System.out.println("updateGame(): Updating bullets."); // Debug
        if (bulletActive) {
            switch (bulletDir) {
                case 0:
                    bulletX -= 10;
                    break; // Left
                case 2:
                    bulletX += 10;
                    break; // Right
                case 4:
                    bulletY -= 10;
                    break; // Up
                case 6:
                    bulletY += 10;
                    break; // Down
            }
            // Turn off if off screen
            if (bulletX < 0 || bulletX > getWidth() || bulletY < 0 || bulletY > getHeight()) {
                bulletActive = false;
            }
        }
        // System.out.println("updateGame(): Finished updating bullets."); // Debug


        // update the level when all money is collected
        // System.out.println("updateGame(): Checking if all money collected."); // Debug
        if (allMoneyCollected()) {
            // System.out.println("updateGame(): All money collected. Leveling up."); // Debug
            level += 1;
            if (level == 2) {
                showLevelUp = true;
                levelUpStartTime = System.currentTimeMillis();
                playSound(new File("levelUp.wav"));
                backgroundFlipped = true;
                horizontal = true;
                // Reset player position for the new level
                playerX = 385;
                playerY = 180;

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
                // Reset player position for the boss level
                playerX = 70;
                playerY = 30;
                boss = new Boss(380, 350); // Spawns boss

                dotMap[4][19] = 3; // make 3 equal to the gun
                dotMap[20][17] = 4; //make 4 equal to health
                dotMap[12][7] = 3;
                dotMap[18][2] = 4;

            } else { // Game win after boss level
                currentState = GameState.GAME_OVER; // Transition to game over state
                handleGameOver(); // Call the method to handle dialogs and transition to RESTART
            }
        }
        // System.out.println("updateGame(): Finished checking all money collected."); // Debug


        // Move officers
        // System.out.println("updateGame(): Moving officers."); // Debug
        Ace.move(maze);
        Stephane.move(maze);
        Jackson.move(maze);
        DonutMan.move(maze);
        // System.out.println("updateGame(): Finished moving officers."); // Debug


        // Check for collisions between player and officers/boss
        // System.out.println("updateGame(): Checking collisions."); // Debug
        checkCollision(Ace);
        checkCollision(Stephane);
        checkCollision(Jackson);
        checkCollision(DonutMan);

        if (bossLevel && boss != null) {
            checkCollision(boss); // Check player collision with boss
        }

        // Check for bullet collision with boss
        if (bossLevel && boss != null && bulletActive) {
            Rectangle bossRect = new Rectangle(boss.x, boss.y, 20, 20);
            Rectangle bulletRect = new Rectangle(bulletX, bulletY, 8, 8);

            if (bulletRect.intersects(bossRect)) {
                boss.takeDamage();
                bulletActive = false;
                score += 50;
                playSound(new File("hitBoss.wav"));

                if (boss.isDefeated()) { // This calls a public method, which is fine
                    playSound(new File("bossDefeated.wav"));
                    playSound(new File("bossDefeated.wav"));
                    score += 1000;
                    boss = null;
                    bossLevel = false;

                    String name = JOptionPane.showInputDialog(this, "You defeated the Boss! You win!\nEnter your name:");
                    if (name == null || name.trim().isEmpty()) name = "Anonymous";

                    List<String[]> leaderboard = loadLeaderboard("leaderboard.txt");
                    leaderboard.add(new String[]{name, String.valueOf(score)});

                    leaderboard.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
                    if (leaderboard.size() > 5) leaderboard = leaderboard.subList(0, 5);

                    saveLeaderboard(leaderboard, "leaderboard.txt");

                    StringBuilder lbText = new StringBuilder("LEADERBOARD:\n");
                    for (int i = 0; i < leaderboard.size(); i++) {
                        lbText.append((i + 1) + ". " + leaderboard.get(i)[0] + " - $" + leaderboard.get(i)[1] + "\n");
                    }
                    JOptionPane.showMessageDialog(this, lbText.toString());

                    System.exit(0);
                }
            }
        }

        // Check for bullet collision with officers
        if (bulletActive) {
            checkBulletCollisionWithOfficer(Ace);
            checkBulletCollisionWithOfficer(Stephane);
            checkBulletCollisionWithOfficer(Jackson);
            checkBulletCollisionWithOfficer(DonutMan);
        }
        // System.out.println("updateGame(): Finished checking collisions."); // Debug


        // Check for gun respawn
        // System.out.println("updateGame(): Checking gun respawn."); // Debug
        if (level >= 3) { // Guns and health spawn from level 3 onwards
            for (int i = 0; i < gunRespawnTimer.length; i++) {
                if (gunRespawnTimer[i] > 0) {
                    gunRespawnTimer[i]--; // Decrement the respawn timer
                } else if (gunRespawnTimer[i] == 0) {
                    int gunRow = gunSpawnPositions[i][0];
                    int gunCol = gunSpawnPositions[i][1];
                    // Only respawn if the spot is empty
                    if (gunRow >= 0 && gunRow < dotMap.length && gunCol >= 0 && gunCol < dotMap[0].length && dotMap[gunRow][gunCol] == 0) { // Added bounds check
                        dotMap[gunRow][gunCol] = 3; // Respawn gun power-up
                        gunRespawnTimer[i] = -1; // Indicate it's respawned and timer is inactive
                    }
                }
            }
        }
        // System.out.println("updateGame(): Finished checking gun respawn."); // Debug


        // Check for health respawn
        // System.out.println("updateGame(): Checking health respawn."); // Debug
        if (level >= 3) { // Guns and health spawn from level 3 onwards
            for (int i = 0; i < healthRespawnTimer.length; i++) {
                if (healthRespawnTimer[i] > 0) {
                    healthRespawnTimer[i]--; // Decrement the respawn timer
                } else if (healthRespawnTimer[i] == 0) {
                    int healthRow = healthSpawnPositions[i][0];
                    int healthCol = healthSpawnPositions[i][1];
                    // Only respawn if the spot is empty
                    if (healthRow >= 0 && healthRow < dotMap.length && healthCol >= 0 && healthCol < dotMap[0].length && dotMap[healthRow][healthCol] == 0) { // Added bounds check
                        dotMap[healthRow][healthCol] = 4; // Respawn health power-up
                        healthRespawnTimer[i] = -1; // Indicate it's respawned and timer is inactive
                    }
                }
            }
        }
        // System.out.println("updateGame(): Finished checking health respawn."); // Debug
        // System.out.println("updateGame(): Ending."); // Debug
    }

    // Handle collision between the player and an Officer (Cop Car)
    void checkCollision(Officer officer) {
        Rectangle playerRect = new Rectangle(playerX, playerY, 16, 16);
        Rectangle officerRect = new Rectangle(officer.x, officer.y, 16, 16);

        if (playerRect.intersects(officerRect)) {
            if (bribeMode) {
                // --- NEW FIXED BRIBE BEHAVIOR ---
                // teleport them back to a clean grid cell
                int gridRow = 5, gridCol = 1;            // pick a valid empty cell
                officer.x = gridCol * tileSize;
                officer.y = gridRow * tileSize;
                score -= 20;
                playSound(new File("pacman_eatghost.wav"));

                // force immediate chase-direction
                officer.dir = officer.chooseDirection(maze);
                return;
            } else {
                lives--; // Decrement lives on collision
                if (lives <= 0) {
                    playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));
                    currentState = GameState.GAME_OVER; // Transition to game over state
                    handleGameOver(); // Call the method to handle dialogs and transition to RESTART
                } else {
                    playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));
                    // Respawn the player
                    if (level == 1) {
                        playerX = 15;
                        playerY = 200;
                    } else {
                        playerX = 385;
                        playerY = 180;
                    }
                }
            }
        }
    }

    // Handle collision between the player and the Boss
    void checkCollision(Boss boss) {
        Rectangle playerRect = new Rectangle(playerX, playerY, 16, 16);
        Rectangle bossRect = new Rectangle(boss.x, boss.y, 20, 20);

        if (playerRect.intersects(bossRect)) {
            lives--; // Decrement lives on collision
            if (lives <= 0) {
                playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));
                currentState = GameState.GAME_OVER; // Transition to game over state
                handleGameOver(); // Call the method to handle dialogs and transition to RESTART
            } else {
                playDeathSounds(new File("Death Sound Robber.wav"), new File("pacman_death2.wav"));
                // Respawn the player
                if (level == 1) {
                    playerX = 15;
                    playerY = 200;
                } else {
                    playerX = 385;
                    playerY = 180;
                }
            }
        }
    }

    // Handle bullet collision with an Officer
    void checkBulletCollisionWithOfficer(Officer officer) {
        if (!bulletActive) return;

        Rectangle officerRect = new Rectangle(officer.x, officer.y, 16, 16);
        Rectangle bulletRect = new Rectangle(bulletX, bulletY, 8, 8);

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

            bulletActive = false;
            playSound(new File("pacman_eatghost.wav"));
            score += 50;
        }
    }


    // Draw the game
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        if (currentState == GameState.START_MENU) {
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

        } else if (currentState == GameState.CHARACTER_SELECT) {
            g.setColor(Color.YELLOW);
            g.setFont(new Font("Arial", Font.BOLD, 36));
            String selectPrompt = "Choose Your Robber";
            int selectPromptWidth = g.getFontMetrics().stringWidth(selectPrompt);
            g.drawString(selectPrompt, (getWidth() - selectPromptWidth) / 2, getHeight() / 4);

            // Display character options
            int startX = (getWidth() - (characterSprites.length * 60 + (characterSprites.length - 1) * 20)) / 2;
            int startY = getHeight() / 2 - 30;
            for (int i = 0; i < characterSprites.length; i++) {
                if (characterSprites[i] != null) {
                    g.drawImage(characterSprites[i], startX + i * 80, startY, 60, 60, null);
                    if (i == selectedCharacterIndex) {
                        g.setColor(Color.WHITE);
                        g.drawRect(startX + i * 80 - 5, startY - 5, 70, 70); // Highlight selected character
                    }
                }
            }

            g.setFont(new Font("Arial", Font.BOLD, 18));
            String confirmPrompt = "Press ENTER to select";
            int confirmPromptWidth = g.getFontMetrics().stringWidth(confirmPrompt);
            g.drawString(confirmPrompt, (getWidth() - confirmPromptWidth) / 2, getHeight() - 50);


        } else if (currentState == GameState.PLAYING || currentState == GameState.GAME_OVER || currentState == GameState.RESTART) {
            if (backgroundFlipped) {
                g.drawImage(flippedBackgroundImage, 0, 0, getWidth(), getHeight(), null);
            } else {
                g.drawImage(backgroundImage, 0, 0, getWidth(), getHeight(), null);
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

            // Draw the single player
            int frame = 0;
            if (playerDir == 0) frame = 1;
            else if (playerDir == 2) frame = 3;
            else if (playerDir == 4) frame = 5;
            else if (playerDir == 6) frame = 7;
            g.drawImage(robberSprite, playerX, playerY, null);


            // Draw Officers (Cop Cars)
            Ace.draw(g, bribeMode);
            Stephane.draw(g, bribeMode);
            Jackson.draw(g, bribeMode);
            DonutMan.draw(g, bribeMode);

            if (bossLevel && boss != null) {
                boss.draw(g, bribeMode);
            }

            // Draw bullet if active
            if (bulletActive) {
                g.setColor(Color.YELLOW);
                g.fillOval(bulletX, bulletY, 10, 10);
            }


            // Draw HUD
            g.setColor(Color.YELLOW);
            g.setFont(new Font("Arial", Font.BOLD, 14));

            // Draw Money on the top left
            g.drawString("Money: $" + score, 10, 15);

            // Draw Lives on the top right
            String livesText = "Lives: " + lives;
            FontMetrics fm = g.getFontMetrics();
            int livesTextWidth = fm.stringWidth(livesText);
            g.drawString(livesText, getWidth() - livesTextWidth - 10, 15); // 10 pixels from the right edge

            String levelText = "Level: " + level;
            int levelTextWidth = g.getFontMetrics().stringWidth(levelText);
            g.drawString(levelText, (getWidth() - levelTextWidth) / 2, 15);

            if (showLevelUp) {
                long elapsed = System.currentTimeMillis() - levelUpStartTime;
                if (elapsed < LEVEL_UP_DURATION) {
                    g.setFont(new Font("Arial", Font.BOLD, 48));
                    g.setColor(Color.YELLOW);
                    String text = "LEVEL UP!";
                    FontMetrics fmBig = g.getFontMetrics();
                    int textWidth = fmBig.stringWidth(text);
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
                    FontMetrics fmBig = g.getFontMetrics();
                    int textWidth = fmBig.stringWidth(text);
                    g.drawString(text, (getWidth() - textWidth) / 2, getHeight() / 2);
                } else {
                    showBossFight = false;
                }
            }

            if (currentState == GameState.GAME_OVER || currentState == GameState.RESTART) {
                g.setFont(new Font("Arial", Font.BOLD, 48));
                g.setColor(Color.RED);
                String text = "GAME OVER!";
                FontMetrics fmBig = g.getFontMetrics();
                int textWidth = fmBig.stringWidth(text);
                g.drawString(text, (getWidth() - textWidth) / 2, getHeight() / 2 - 30); // Slightly higher

                g.setFont(new Font("Arial", Font.BOLD, 24));
                g.setColor(Color.YELLOW);
                String restartText = "Press R to Restart";
                FontMetrics fmSmall = g.getFontMetrics();
                int restartTextWidth = fmSmall.stringWidth(restartText);
                g.drawString(restartText, (getWidth() - restartTextWidth) / 2, getHeight() / 2 + 20);

            }
        }
    }

    // Handle key presses (Single-player)
    @Override
    public void keyPressed(KeyEvent e) {
        int key = e.getKeyCode();

        if (currentState == GameState.START_MENU) {
            if (key == KeyEvent.VK_ENTER) {
                currentState = GameState.CHARACTER_SELECT; // Transition to character select
            } else if (key == KeyEvent.VK_L) {
                viewLeaderboard(); // Show the leaderboard
            }
        } else if (currentState == GameState.CHARACTER_SELECT) {
            if (key == KeyEvent.VK_LEFT) {
                selectedCharacterIndex = (selectedCharacterIndex - 1 + characterSpritePaths.length) % characterSpritePaths.length;
            } else if (key == KeyEvent.VK_RIGHT) {
                selectedCharacterIndex = (selectedCharacterIndex + 1) % characterSpritePaths.length;
            } else if (key == KeyEvent.VK_ENTER) {
                resetGame(); // Reset game state and start with selected character
            }
        } else if (currentState == GameState.PLAYING) {
            int newDir = -1;
            if (key == KeyEvent.VK_LEFT) newDir = 0;
            if (key == KeyEvent.VK_RIGHT) newDir = 2;
            if (key == KeyEvent.VK_UP) newDir = 4;
            if (key == KeyEvent.VK_DOWN) newDir = 6;

            if (newDir != -1) {
                playerDir = newDir;
            }

            if (key == KeyEvent.VK_SPACE && gunMode && ammoCounter > 0) {
                shootBullet();
                ammoCounter--;
                if (ammoCounter == 0) gunMode = false;
                playSound(new File("gunshot.wav"));
            }
        } else if (currentState == GameState.RESTART) {
            if (key == KeyEvent.VK_R) {
                // Transition to character select
                currentState = GameState.CHARACTER_SELECT;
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