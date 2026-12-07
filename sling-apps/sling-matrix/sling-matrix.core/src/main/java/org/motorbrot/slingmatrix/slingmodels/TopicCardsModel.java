package org.motorbrot.slingmatrix.slingmodels;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import org.apache.sling.api.SlingJakartaHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.motorbrot.slingmatrix.link.LinkBuilder;

/**
 * Backing model for the {@code sling-matrix/components/topic-cards} component.
 *
 * <p>
 * Renders a grid of Matrix-styled navigation cards in one of two modes:
 * </p>
 * <ul>
 *   <li>{@code children} (default) — lists navigable child pages of
 *       {@code sourcePath} (or the enclosing page when blank).</li>
 *   <li>{@code curated} — resolves each newline-separated path in
 *       {@code curatedPaths} (absolute or relative to the site homepage).</li>
 * </ul>
 * <p>
 * Every card pulls its title, description, optional {@code navTag} badge, and
 * child count directly from the target page's JCR properties so links and
 * summaries never drift out of sync.
 * </p>
 */
@Model(adaptables = SlingJakartaHttpServletRequest.class)
public class TopicCardsModel {

    private static final String MODE_CURATED = "curated";
    private static final String MODE_CHILDREN = "children";

    private final String headline;
    private final String intro;
    private final String mode;
    private final String columns;
    private final String sourcePath;
    private final String curatedPaths;
    private final List<Card> cards = new ArrayList<>();

    @Inject
    public TopicCardsModel(@Self SlingJakartaHttpServletRequest request,
                           @OSGiService LinkBuilder linkBuilder) {
        Resource component = request.getResource();
        ResourceResolver resolver = request.getResourceResolver();
        ValueMap props = component.getValueMap();

        this.headline = props.get("headline", String.class);
        this.intro = props.get("intro", String.class);
        String rawMode = props.get("mode", MODE_CHILDREN);
        this.mode = MODE_CURATED.equals(rawMode) ? MODE_CURATED : MODE_CHILDREN;
        String rawCols = props.get("columns", "3");
        this.columns = "2".equals(rawCols) ? "2" : "3";
        this.sourcePath = props.get("sourcePath", "");
        this.curatedPaths = props.get("curatedPaths", "");

        Resource currentPage = NavigationSupport.findEnclosingPage(component);
        Resource home = NavigationSupport.findHome(currentPage != null ? currentPage : component);

        if (MODE_CURATED.equals(this.mode)) {
            populateCurated(resolver, home, linkBuilder);
        } else {
            populateChildren(resolver, currentPage, home, linkBuilder);
        }
    }

    private void populateChildren(ResourceResolver resolver, Resource currentPage,
                                  Resource home, LinkBuilder linkBuilder) {
        Resource parent = resolveTarget(resolver, sourcePath, home);
        if (parent == null) {
            parent = currentPage;
        }
        for (Resource child : NavigationSupport.navigableChildren(parent)) {
            addCard(child, linkBuilder);
        }
    }

    private void populateCurated(ResourceResolver resolver, Resource home, LinkBuilder linkBuilder) {
        if (curatedPaths == null || curatedPaths.isBlank()) {
            return;
        }
        for (String line : curatedPaths.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            Resource target = resolveTarget(resolver, trimmed, home);
            if (target != null && NavigationSupport.isNavigable(target)) {
                addCard(target, linkBuilder);
            }
        }
    }

    private static Resource resolveTarget(ResourceResolver resolver, String path, Resource home) {
        if (path == null || path.isBlank()) {
            return null;
        }
        String clean = path.trim();
        if (clean.startsWith("/")) {
            return resolver.getResource(clean);
        }
        if (home != null) {
            return resolver.getResource(home.getPath() + "/" + clean);
        }
        return null;
    }

    private void addCard(Resource target, LinkBuilder linkBuilder) {
        String url = NavigationSupport.resolveUrl(target, linkBuilder);
        if (url == null) {
            return;
        }
        String title = NavigationSupport.title(target);
        String description = NavigationSupport.description(target);
        List<Resource> children = NavigationSupport.navigableChildren(target);
        int childCount = children.size();
        String badge = NavigationSupport.navTag(target);
        if (badge == null && childCount > 0) {
            badge = childCount + (childCount == 1 ? " topic" : " topics");
        }
        String actionLabel = childCount > 0 ? "Explore section" : "Read";
        cards.add(new Card(title, description, badge, url, childCount, actionLabel));
    }

    public String getHeadline() {
        return headline;
    }

    public String getIntro() {
        return intro;
    }

    public String getMode() {
        return mode;
    }

    public String getColumns() {
        return columns;
    }

    public String getSourcePath() {
        return sourcePath;
    }

    public String getCuratedPaths() {
        return curatedPaths;
    }

    public List<Card> getCards() {
        return cards;
    }

    public boolean isEmpty() {
        return cards.isEmpty();
    }

    /** A single topic card rendered by the component. */
    public static final class Card {
        private final String title;
        private final String description;
        private final String badge;
        private final String url;
        private final int childCount;
        private final String actionLabel;

        Card(String title, String description, String badge, String url,
             int childCount, String actionLabel) {
            this.title = title;
            this.description = description;
            this.badge = badge;
            this.url = url;
            this.childCount = childCount;
            this.actionLabel = actionLabel;
        }

        public String getTitle() {
            return title;
        }

        public String getDescription() {
            return description;
        }

        public String getBadge() {
            return badge;
        }

        public String getUrl() {
            return url;
        }

        public int getChildCount() {
            return childCount;
        }

        public String getActionLabel() {
            return actionLabel;
        }
    }
}
