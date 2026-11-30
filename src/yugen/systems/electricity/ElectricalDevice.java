package yugen.systems.electricity;

//shared capabilities implemented by yugen electrical buildings
//all values are expressed in power per second or whole impelles
public interface ElectricalDevice{
    default boolean isElectricalSource(){
        return false;
    }

    default long electricalProduction(){
        return 0L;
    }

    default int electricalImpelles(){
        return -1;
    }

    default boolean isElectricalConsumer(){
        return false;
    }

    default long electricalDemand(){
        return 0L;
    }

    default int minimumImpelles(){
        return 0;
    }

    default int maximumImpelles(){
        return Integer.MAX_VALUE;
    }
}
