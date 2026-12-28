package pk.edu.nfciet.shopease;
public final class AddressPinTest {
    public static void main(String[] args){
        assert AddressPinPolicy.moved(false,0,0,31,73);
        assert !AddressPinPolicy.moved(true,31,73,31,73);
        assert AddressPinPolicy.moved(true,31,73,32,73);
        assert AddressPinPolicy.moved(true,31,73,31,74);
        assert AddressPinPolicy.field(true,"Old street","New street").equals("New street");
        assert AddressPinPolicy.field(true,"Old city","").isEmpty();
        assert AddressPinPolicy.field(false,"Old city",null).equals("Old city");
        assert AddressPinPolicy.field(false,"Old city","New city").equals("New city");
        assert AddressPinPolicy.field(true,"Old street","   ").isEmpty();
        assert !PickupPolicy.validCoordinates(Double.NaN,73);
        assert !PickupPolicy.validCoordinates(31,181);
        assert PickupPolicy.validCoordinates(31.4187,73.0791);
        System.out.println("AddressPinTest: 12 assertions passed");
    }
}
