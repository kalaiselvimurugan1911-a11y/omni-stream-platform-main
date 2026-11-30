package com.streamhub.model;

/**
 * A normalized view of "a live stream" regardless of which platform it came
 * from. Controllers and templates only ever deal with this shape, so adding
 * a third or fourth platform later doesn't touch the dashboard/watch views.
 */
public class StreamItem {

    private Platform platform;
    private String title;
    private String channelName;
    private String category;
    private String thumbnailUrl;

    /** YouTube: the videoId used for the embed URL. */
    private String videoId;

    /** Twitch: the channel login used for the embed URL. */
    private String channelLogin;

    private long viewerCount;

    public StreamItem() {
    }

    public StreamItem(Platform platform, String title, String channelName, String category,
                       String thumbnailUrl, String videoId, String channelLogin, long viewerCount) {
        this.platform = platform;
        this.title = title;
        this.channelName = channelName;
        this.category = category;
        this.thumbnailUrl = thumbnailUrl;
        this.videoId = videoId;
        this.channelLogin = channelLogin;
        this.viewerCount = viewerCount;
    }

    /** Convenience for the "watch" link so templates don't need per-platform branching. */
    public String getWatchQuery() {
        if (platform == Platform.YOUTUBE) {
            return "platform=YOUTUBE&videoId=" + videoId;
        }
        return "platform=TWITCH&channel=" + channelLogin;
    }

    public Platform getPlatform() {
        return platform;
    }

    public void setPlatform(Platform platform) {
        this.platform = platform;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getChannelName() {
        return channelName;
    }

    public void setChannelName(String channelName) {
        this.channelName = channelName;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public void setThumbnailUrl(String thumbnailUrl) {
        this.thumbnailUrl = thumbnailUrl;
    }

    public String getVideoId() {
        return videoId;
    }

    public void setVideoId(String videoId) {
        this.videoId = videoId;
    }

    public String getChannelLogin() {
        return channelLogin;
    }

    public void setChannelLogin(String channelLogin) {
        this.channelLogin = channelLogin;
    }

    public long getViewerCount() {
        return viewerCount;
    }

    public void setViewerCount(long viewerCount) {
        this.viewerCount = viewerCount;
    }
}
