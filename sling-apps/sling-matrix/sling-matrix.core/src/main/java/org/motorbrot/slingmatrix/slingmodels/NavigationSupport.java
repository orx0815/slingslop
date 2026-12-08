package org.motorbrot.slingmatrix.slingmodels;

import java.util.ArrayList;
import java.util.List;

import org.apache.sling.api.resource.Resource;
import org.motorbrot.slingmatrix.link.LinkBuilder;

/**
 * Shared tree-walking helpers for {@link NavigationModel},
 * {@link StoryTrailModel}, and {@link TopicCardsModel}.
 */
final class NavigationSupport {

    static final String NN_CONTENT = "jcr:content";
    static final String PN_TITLE = "jcr:title";
    static final String PN_DESCRIPTION = "jcr:description";
    static final String PN_NAV_TAG = "navTag";
    static final String PN_RESOURCE_TYPE = "sling:resourceType";
    static final String RT_PAGE = "sling-matrix/pages/page";
    static final String RT_HOMEPAGE_SUFFIX = "/homepage";

    private NavigationSupport() {
    }

    /** A resource is a page when it has a {@code jcr:content} child node. */
    static boolean isPage(Resource resource) {
        return resource != null && resource.getChild(NN_CONTENT) != null;
    }

    /** A resource belongs in site navigation when it is (or contains) a page. */
    static boolean isNavigable(Resource resource) {
        if (resource == null) {
            return false;
        }
        String name = resource.getName();
        if (name.startsWith("jcr:") || name.startsWith("rep:") || name.startsWith("sling:")) {
            return false;
        }
        if (isPage(resource)) {
            return true;
        }
        for (Resource child : resource.getChildren()) {
            if (isNavigable(child)) {
                return true;
            }
        }
        return false;
    }

    /** Returns direct navigable children of {@code resource} in JCR order. */
    static List<Resource> navigableChildren(Resource resource) {
        List<Resource> result = new ArrayList<>();
        if (resource == null) {
            return result;
        }
        for (Resource child : resource.getChildren()) {
            if (isNavigable(child)) {
                result.add(child);
            }
        }
        return result;
    }

    static String title(Resource resource) {
        Resource content = resource.getChild(NN_CONTENT);
        if (content != null) {
            String contentTitle = content.getValueMap().get(PN_TITLE, String.class);
            if (contentTitle != null && !contentTitle.isBlank()) {
                return contentTitle;
            }
        }
        String ownTitle = resource.getValueMap().get(PN_TITLE, String.class);
        if (ownTitle != null && !ownTitle.isBlank()) {
            return ownTitle;
        }
        return resource.getName();
    }

    static String description(Resource resource) {
        Resource content = resource.getChild(NN_CONTENT);
        if (content != null) {
            String contentDesc = content.getValueMap().get(PN_DESCRIPTION, String.class);
            if (contentDesc != null && !contentDesc.isBlank()) {
                return contentDesc;
            }
        }
        String ownDesc = resource.getValueMap().get(PN_DESCRIPTION, String.class);
        if (ownDesc != null && !ownDesc.isBlank()) {
            return ownDesc;
        }
        return null;
    }

    static String navTag(Resource resource) {
        Resource content = resource.getChild(NN_CONTENT);
        if (content != null) {
            String tag = content.getValueMap().get(PN_NAV_TAG, String.class);
            if (tag != null && !tag.isBlank()) {
                return tag;
            }
        }
        String ownTag = resource.getValueMap().get(PN_NAV_TAG, String.class);
        if (ownTag != null && !ownTag.isBlank()) {
            return ownTag;
        }
        return null;
    }

    /**
     * Externalizes a page's URL, or falls back to the first navigable child's
     * URL when {@code resource} is a folder-only section.
     */
    static String resolveUrl(Resource resource, LinkBuilder linkBuilder) {
        if (resource == null) {
            return null;
        }
        if (isPage(resource)) {
            return linkBuilder.toUrl(resource);
        }
        for (Resource child : resource.getChildren()) {
            if (isNavigable(child)) {
                String childUrl = resolveUrl(child, linkBuilder);
                if (childUrl != null) {
                    return childUrl;
                }
            }
        }
        return null;
    }

    /** Walks up from {@code resource} to the page node that encloses it. */
    static Resource findEnclosingPage(Resource resource) {
        Resource r = resource;
        while (r != null) {
            if (isPage(r) || RT_PAGE.equals(r.getResourceType())) {
                return r;
            }
            r = r.getParent();
        }
        return null;
    }

    /**
     * Walks up from the current page to the site homepage — the ancestor whose
     * {@code jcr:content} carries a {@code .../homepage} resource type.
     */
    static Resource findHome(Resource page) {
        Resource r = page;
        Resource highestPage = null;
        while (r != null) {
            Resource content = r.getChild(NN_CONTENT);
            if (content != null) {
                String rt = content.getValueMap().get(PN_RESOURCE_TYPE, "");
                if (rt.endsWith(RT_HOMEPAGE_SUFFIX)) {
                    return r;
                }
                highestPage = r;
            }
            r = r.getParent();
        }
        return highestPage;
    }
}
