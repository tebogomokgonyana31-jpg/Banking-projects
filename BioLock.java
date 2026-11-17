import org.opencv.core.Mat;
import org.opencv.core.MatOfRect;
import org.opencv.core.Rect;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.highgui.HighGui;
import org.opencv.imgproc.Imgproc;
import org.opencv.videoio.VideoCapture;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.TargetDataLine;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Font;
import java.io.File;
import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.opencv.videoio.VideoCapture;

/**
 * BioLock - 3-step biometric gate (face, 3 blinks, spoken PIN).
 * When all three pass, the loan centre (LoanApp) opens.
 *
 * Needs in the project folder:
 *   haarcascade_frontalface_default.xml
 *   haarcascade_eye.xml
 *   vosk-model-small-en-us-0.15/   (folder)
 */
public class BioLock {

    // ------------------------------------------------------------ SETTINGS
    static final String FACE_CASCADE = "haarcascade_frontalface_default.xml";
    static final String EYE_CASCADE = "haarcascade_eye.xml";
    static final String VOSK_MODEL = "vosk-model-small-en-us-0.15";
    // Demo PIN only. A real bank app must never hard-code a PIN.
    static final String PIN_PHRASE = "one two three four";
    static final int MAX_VOICE_ATTEMPTS = 3;

    // --------------------------------------------------------------- STATE
    static JFrame window;
    static JLabel statusLabel;
    static JButton faceBtn, blinkBtn, voiceBtn;
    static volatile boolean faceOk, blinkOk, voiceOk, busy;
    static int voiceAttempts = 0;
    static VideoCapture camera;
    static Object faceDetector, eyeDetector;
    static Model voiceModel;

    interface Task { void run() throws Exception; }

    public static void main(String[] args) {
        nu.pattern.OpenCV.loadLocally();
        camera = new VideoCapture(0);
        try {
            faceDetector = createCascadeClassifier(FACE_CASCADE);
            eyeDetector = createCascadeClassifier(EYE_CASCADE);
        } catch (Exception ex) {
            faceDetector = null;
            eyeDetector = null;
            System.err.println("OpenCV cascade loading failed: " + ex.getMessage());
        }
        LibVosk.setLogLevel(LogitgLevel.WARNINGS);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (camera != null) camera.release();
        }));

        SwingUtilities.invokeLater(BioLock::buildWindow);
    }

    // ------------------------------------------------------------------ UI
    static void buildWindow() {
        window = new JFrame("BioLock - 3 Checks");
        window.setSize(500, 300);
        window.setLayout(null);
        window.setLocationRelativeTo(null);
        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JLabel title = new JLabel("BioLock", SwingConstants.CENTER);
        title.setFont(new Font("Arial", Font.BOLD, 24));
        title.setBounds(50, 15, 400, 40);
        window.add(title);

        statusLabel = new JLabel("Step 1: Verify your face", SwingConstants.CENTER);
        statusLabel.setBounds(20, 65, 460, 30);
        window.add(statusLabel);

        faceBtn = new JButton("1. FACE");
        faceBtn.setBounds(30, 120, 130, 50);
        window.add(faceBtn);

        blinkBtn = new JButton("2. BLINK x3");
        blinkBtn.setBounds(185, 120, 130, 50);
        window.add(blinkBtn);

        voiceBtn = new JButton("3. VOICE PIN");
        voiceBtn.setBounds(340, 120, 130, 50);
        window.add(voiceBtn);

        JButton checkBtn = new JButton("CHECK IF ALL 3 PASSED");
                static Object camera;
        checkBtn.setOpaque(true);
        checkBtn.setBackground(new Color(0, 130, 0));
        checkBtn.setForeground(Color.WHITE);
        window.add(checkBtn);

        faceBtn.addActionListener(e -> runAsync(BioLock::runFace));
        blinkBtn.addActionListener(e -> runAsync(BioLock::runBlink));
                    camera = createCamera();
        checkBtn.addActionListener(e -> checkAll());

        window.setVisible(true);

        if (!camera.isOpened()) {
            statusLabel.setText("Camera not found - connect it and restart");
        } else if (!classifiersReady()) {
            statusLabel.setText("Haar cascade XML files not found in project folder");
        }
    }

                        if (camera != null) callMethod(camera, "release");
        return classifierReady(faceDetector) && classifierReady(eyeDetector);
    }

    static boolean classifierReady(Object detector) {
        return detector != null && !Boolean.TRUE.equals(callMethod(detector, "empty"));
    }

    static Object createCascadeClassifier(String fileName) {
        try {
            Class<?> classifierType = Class.forName("org.opencv.objdetect.CascadeClassifier");
            Object detector = classifierType.getDeclaredConstructor().newInstance();
            if (!(Boolean) callMethod(detector, "load", fileName)) {
                return null;
            }
            return detector;
        } catch (Exception ex) {
            System.err.println("OpenCV cascade loading failed: " + ex.getMessage());
            return null;
        }
    }

    static Object callMethod(Object target, String methodName, Object... args) {
        try {
            Class<?>[] parameterTypes = new Class<?>[args.length];
            for (int i = 0; i < args.length; i++) {
                parameterTypes[i] = args[i].getClass();
            }
            Method method = target.getClass().getMethod(methodName, parameterTypes);
            return method.invoke(target, args);
        } catch (Exception ex) {
            throw new IllegalStateException("OpenCV call failed for " + methodName, ex);
        }
    }

    static MatOfRect detectMultiScale(Object detector, Mat source, double scaleFactor, int minNeighbors,
                                     int flags, Size minSize, Size maxSize) {
        MatOfRect detections = new MatOfRect();
        try {
            Method method = detector.getClass().getMethod(
                    "detectMultiScale", Mat.class, MatOfRect.class, double.class, int.class, int.class,
                    Size.class, Size.class);
            method.invoke(detector, source, detections, scaleFactor, minNeighbors, flags, minSize, maxSize);
        } catch (Exception ex) {
            throw new IllegalStateException("Cascade detection failed", ex);
        }
        return detections;
    }

                    if (camera == null || !Boolean.TRUE.equals(callMethod(camera, "isOpened"))) {
        SwingUtilities.invokeLater(() -> statusLabel.setText(msg));
    }

    static void markDone(JButton b) {
        SwingUtilities.invokeLater(() -> {
            b.setOpaque(true);
            b.setBackground(Color.GREEN);
        });
    }

    /** Runs a check on a background thread, one at a time. */
    static void runAsync(Task task) {
        if (busy) return;
        busy = true;
        new Thread(() -> {
            try {
                task.run();
            } catch (Exception ex) {
                setStatus("Error: " + ex.getMessage());
            } finally {
                HighGui.destroyAllWindows();
                busy = false;
            }
        }).start();
    }

    static boolean cameraReady() {
        if (camera == null || !camera.isOpened()) {
            setStatus("Camera not found - check it is connected");
            return false;
        }
        if (!classifiersReady()) {
            setStatus("Haar cascade XML files not found in project folder");
            return false;
        }
        return true;
    }

    // --------------------------------------------------------- 1. FACE
    static void runFace() {
        if (!cameraReady()) return;
        setStatus("Show your face to the camera...");
        boolean found = false;
        Mat frame = new Mat();
        for (int i = 0; i < 80 && !found; i++) {
            if (!camera.read(frame) || frame.empty()) continue;
            if (largestFace(toGray(frame)) != null) {
                found = true;
                break;
            }
            HighGui.imshow("1. FACE", frame);
            HighGui.waitKey(30);
        }
        HighGui.destroyAllWindows();
        if (found) {
            faceOk = true;
            markDone(faceBtn);
            setStatus("FACE OK - now blink 3 times");
        } else {
            setStatus("No face found - try again");
        }
    }

    // ------------------------------------------------------- 2. BLINK x3
    static void runBlink() {
        if (!faceOk) { setStatus("Do FACE first!"); return; }
        if (!cameraReady()) return;
        setStatus("Blink 3 TIMES...");

        int blinks = 0;
        int closedFrames = 0;
        boolean eyesWereOpen = false;
        Mat frame = new Mat();

        for (int i = 0; i < 300 && blinks < 3; i++) {
            if (!camera.read(frame) || frame.empty()) continue;

            Mat gray = toGray(frame);
            Rect face = largestFace(gray);

            // A blink only counts while a face is actually in view.
            if (face != null) {
                Imgproc.rectangle(frame, face.tl(), face.br(), new Scalar(0, 255, 0), 2);
                    if (camera == null || !Boolean.TRUE.equals(callMethod(camera, "isOpened"))) {
                // Look for eyes in the upper half of the face only.
                Mat upperFace = gray.submat(new Rect(face.x, face.y, face.width, face.height / 2));
                MatOfRect eyes = detectMultiScale(eyeDetector, upperFace, 1.1, 5, 0, new Size(20, 20), new Size());
                boolean eyesOpen = eyes.toArray().length > 0;

                if (eyesOpen) {
                    // Eyes just reopened after a short closure = one blink.
                    if (eyesWereOpen && closedFrames >= 1 && closedFrames <= 12) {
                        blinks++;
                        setStatus("Blink " + blinks + "/3 detected...");
                    }
                    closedFrames = 0;
                    eyesWereOpen = true;
                } else {
                    closedFrames++;
                }
            } else {
                        if (!Boolean.TRUE.equals(callMethod(camera, "read", frame)) || frame.empty()) continue;
                closedFrames = 0;
                eyesWereOpen = false;
            }

            HighGui.imshow("2. BLINK " + blinks + "/3", frame);
            HighGui.waitKey(30);
        }
        HighGui.destroyAllWindows();

        if (blinks >= 3) {
            blinkOk = true;
            markDone(blinkBtn);
            setStatus("BLINK x3 OK - now say your PIN");
        } else {
            setStatus("Only " + blinks + "/3 blinks - try again");
        }
    }

    // --------------------------------------------------------- 3. VOICE
    static void runVoice() throws Exception {
        if (!faceOk || !blinkOk) { setStatus("Do FACE + BLINK first!"); return; }
        if (voiceAttempts >= MAX_VOICE_ATTEMPTS) {
            setStatus("LOCKED - too many wrong PIN attempts. Restart BioLock.");
            return;
        }
        if (!new File(VOSK_MODEL).isDirectory()) {
            setStatus("Vosk model folder not found: " + VOSK_MODEL);
            return;
        }
                        if (!Boolean.TRUE.equals(callMethod(camera, "read", frame)) || frame.empty()) continue;
        setStatus("Listening... say the PIN");
        AudioFormat fmt = new AudioFormat(16000, 16, 1, true, false);
        String heard = "";

        try (Recognizer rec = new Recognizer(getModel(), 16000);
             TargetDataLine mic = AudioSystem.getTargetDataLine(fmt)) {
            mic.open(fmt);
            mic.start();
            byte[] buf = new byte[4096];
            long start = System.currentTimeMillis();
            while (System.currentTimeMillis() - start < 7000) {
                int n = mic.read(buf, 0, buf.length);
                if (n < 0) break;
                if (rec.acceptWaveForm(buf, n)) {
                    heard = extractText(rec.getResult());
                    if (!heard.isEmpty()) break;
                }
            }
            // Speaker never paused: take whatever was heard so far.
            if (heard.isEmpty()) heard = extractText(rec.getFinalResult());
        }

        if (heard.equals(PIN_PHRASE)) {
            voiceOk = true;
            markDone(voiceBtn);
            setStatus("VOICE OK - ALL 3 DONE! Press CHECK");
        } else {
            voiceAttempts++;
            int left = MAX_VOICE_ATTEMPTS - voiceAttempts;
            setStatus("Wrong PIN (heard: \"" + heard + "\"). Attempts left: " + left);
        }
    }

    static synchronized Model getModel() throws Exception {
        if (voiceModel == null) voiceModel = new Model(VOSK_MODEL);
        return voiceModel;
    }

    /** Vosk returns JSON like {"text" : "one two three four"}; pull out the text. */
    static String extractText(String json) {
        Matcher m = Pattern.compile("\"text\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1).trim().toLowerCase() : "";
    }

    // ------------------------------------------------------------- CHECK
    static void checkAll() {
        if (faceOk && blinkOk && voiceOk) {
            statusLabel.setText("ALL 3 PASSED - ACCESS GRANTED!");
            if (camera != null) camera.release();
            window.dispose();
            LoanApp.open();
        } else {
            statusLabel.setText("Not done yet - Face:" + faceOk + " Blink:" + blinkOk + " Voice:" + voiceOk);
        }
    }

    // ----------------------------------------------------------- HELPERS
    static Mat toGray(Mat frame) {
        Mat gray = new Mat();
        Imgproc.cvtColor(frame, gray, Imgproc.COLOR_BGR2GRAY);
        return gray;
    }

    /** Returns the biggest face in the image, or null if none. */
    static Rect largestFace(Mat gray) {
        if (!classifierReady(faceDetector)) return null;
        MatOfRect faces = detectMultiScale(faceDetector, gray, 1.1, 5, 0, new Size(80, 80), new Size());
        Rect best = null;
        for (Rect r : faces.toArray()) {
            if (best == null || r.area() > best.area()) best = r;
        }
        return best;
    }
}
