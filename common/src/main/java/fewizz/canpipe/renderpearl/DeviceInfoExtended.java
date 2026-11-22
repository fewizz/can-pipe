package fewizz.canpipe.renderpearl;

public record DeviceInfoExtended(
    DeviceLimitsExtended limits
) {

    public record DeviceLimitsExtended(
        int maxColorAttachments
    ) {}

}
