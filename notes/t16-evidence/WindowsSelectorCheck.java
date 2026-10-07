import java.nio.channels.Selector;

class WindowsSelectorCheck {
    public static void main(String[] args) throws Exception {
        try (var selector = Selector.open()) {
            System.out.println("SELECTOR_OK");
        }
    }
}
