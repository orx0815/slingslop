package org.motorbrot.slingmatrix.slingmodels;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.inject.Inject;

import org.apache.sling.api.SlingJakartaHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.motorbrot.slingmatrix.link.LinkBuilder;

/**
 * Backing model for in-page story wayfinding: top breadcrumbs and the bottom
 * previous / up / next reading trail, both derived directly from the JCR
 * content tree.
 */
@Model(adaptables = SlingJakartaHttpServletRequest.class)
public class StoryTrailModel {

    private final boolean homePage;
    private final List<TrailLink> breadcrumbs = new ArrayList<>();
    private final TrailLink parent;
    private final TrailLink previous;
    private final TrailLink next;
    private final String positionLabel;

    @Inject
    public StoryTrailModel(@Self SlingJakartaHttpServletRequest request,
                           @OSGiService LinkBuilder linkBuilder) {
        Resource start = request.getResource();
        Resource currentPage = NavigationSupport.findEnclosingPage(start);
        Resource home = NavigationSupport.findHome(currentPage != null ? currentPage : start);

        if (currentPage == null || home == null || currentPage.getPath().equals(home.getPath())) {
            this.homePage = true;
            this.parent = null;
            this.previous = null;
            this.next = null;
            this.positionLabel = null;
            return;
        }

        this.homePage = false;

        // Build breadcrumb trail from home down to currentPage.
        List<Resource> chain = new ArrayList<>();
        Resource cursor = currentPage;
        while (cursor != null) {
            chain.add(cursor);
            if (cursor.getPath().equals(home.getPath())) {
                break;
            }
            cursor = cursor.getParent();
        }
        Collections.reverse(chain);
        for (int i = 0; i < chain.size(); i++) {
            Resource node = chain.get(i);
            boolean isCurrent = i == chain.size() - 1;
            boolean isHome = node.getPath().equals(home.getPath());
            String label = isHome ? "Home" : NavigationSupport.title(node);
            String url = NavigationSupport.resolveUrl(node, linkBuilder);
            breadcrumbs.add(new TrailLink(label, url, isCurrent));
        }

        // Immediate parent for "Up to <section>" link.
        Resource parentRes = currentPage.getParent();
        if (parentRes != null) {
            boolean parentIsHome = parentRes.getPath().equals(home.getPath());
            String parentLabel = parentIsHome ? "Home" : NavigationSupport.title(parentRes);
            String parentUrl = NavigationSupport.resolveUrl(parentRes, linkBuilder);
            this.parent = parentUrl != null ? new TrailLink(parentLabel, parentUrl, false) : null;
        } else {
            this.parent = null;
        }

        // Sibling prev / next links in JCR child order.
        List<Resource> siblings = NavigationSupport.navigableChildren(parentRes);
        int index = -1;
        for (int i = 0; i < siblings.size(); i++) {
            if (siblings.get(i).getPath().equals(currentPage.getPath())) {
                index = i;
                break;
            }
        }

        if (index > 0) {
            Resource prevRes = siblings.get(index - 1);
            this.previous = new TrailLink(
                    NavigationSupport.title(prevRes),
                    NavigationSupport.resolveUrl(prevRes, linkBuilder),
                    false);
        } else {
            this.previous = null;
        }

        if (index >= 0 && index < siblings.size() - 1) {
            Resource nextRes = siblings.get(index + 1);
            this.next = new TrailLink(
                    NavigationSupport.title(nextRes),
                    NavigationSupport.resolveUrl(nextRes, linkBuilder),
                    false);
        } else {
            this.next = null;
        }

        if (index >= 0 && siblings.size() > 1) {
            this.positionLabel = (index + 1) + " / " + siblings.size();
        } else {
            this.positionLabel = null;
        }
    }

    public boolean isHomePage() {
        return homePage;
    }

    public List<TrailLink> getBreadcrumbs() {
        return breadcrumbs;
    }

    public boolean isHasBreadcrumbs() {
        return !homePage && !breadcrumbs.isEmpty();
    }

    public TrailLink getParent() {
        return parent;
    }

    public TrailLink getPrevious() {
        return previous;
    }

    public TrailLink getNext() {
        return next;
    }

    public String getPositionLabel() {
        return positionLabel;
    }

    public boolean isHasTrail() {
        return !homePage && (previous != null || next != null || parent != null);
    }

    /** A single navigation link in breadcrumbs or the story trail. */
    public static final class TrailLink {
        private final String title;
        private final String url;
        private final boolean current;

        TrailLink(String title, String url, boolean current) {
            this.title = title;
            this.url = url;
            this.current = current;
        }

        public String getTitle() {
            return title;
        }

        public String getUrl() {
            return url;
        }

        public boolean isCurrent() {
            return current;
        }
    }
}
