package psgtech.cse.linkedindataextractor.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "fallback_chain")
public class FallbackChain {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private LinkedInAccount account;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "routing_id", nullable = false)
    private Routing routing;

    @Column(name = "position", nullable = false)
    private Integer position;

    protected FallbackChain() {
    }

    public FallbackChain(LinkedInAccount account, Routing routing, Integer position) {
        this.account = account;
        this.routing = routing;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public LinkedInAccount getAccount() {
        return account;
    }

    public Routing getRouting() {
        return routing;
    }

    public Integer getPosition() {
        return position;
    }

    public void setPosition(Integer position) {
        this.position = position;
    }
}
